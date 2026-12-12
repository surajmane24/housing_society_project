package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Security tester, F-002 slice B (05-security-report.md, section "Slice B"). SEC-26, SEC-27 (F-002 part) and SEC-30 were fixed in
 * F-003 slice 0 (T-2, T-6, T-4) and their tests turned round. Tests named {@code knownGap_} prove a finding
 * and PASS while the gap is open: when the gap is fixed they turn red; then turn them round (assert the safe behaviour)
 * and drop the prefix. The other tests protect what the slice B round showed to be safe. Added by the security tester; no
 * developer or tester test was changed.
 */
class SecuritySliceBIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired JdbcTemplate jdbc;

    private long version(UUID memberId) {
        return jdbc.queryForObject("select version from society_member where id = ?", Long.class, memberId);
    }

    private int auditRows(UUID memberId) {
        return jdbc.queryForObject("select count(*) from audit_log where target_id = ?", Integer.class, memberId);
    }

    // ---- SEC-26 (Medium): the full-number search is an oracle that gives away the number ----

    /**
     * SEC-26 (fixed in F-003 T-2, turned round from knownGap_). A Committee member sees the last four digits of every number
     * (masked). Trying complete numbers that end in those four digits used to tell him which one is right (at most 400,000
     * tries). Now a search by more than 4 digits finds nobody by number, so no guess is ever confirmed.
     */
    @Test
    void aCommitteeMemberCannotConfirmAGuessedFullNumber() throws Exception {
        LoggedIn committee = login.active(Set.of(Role.COMMITTEE_MEMBER));
        MobileNumber secret = TestLogin.randomMobile();
        login.member(committee.society(), secret, "Secret Number", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String digits = secret.e164().substring(3);
        String last4 = digits.substring(6);
        // what the committee member sees
        mvc.perform(get("/api/v1/people").param("search", last4).header("Authorization", committee.bearer()))
                .andExpect(jsonPath("$.items[?(@.name=='Secret Number')].maskedMobile").value(secret.masked()));
        // ten guesses for the first six digits, one of them right
        int realPrefix = Integer.parseInt(digits.substring(0, 6));
        List<String> hits = new ArrayList<>();
        for (int p = realPrefix - 5; p < realPrefix + 5; p++) {
            String guess = String.format("%06d", p) + last4;
            String body = mvc.perform(get("/api/v1/people").param("search", guess).header("Authorization", committee.bearer()))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            if (body.contains("Secret Number")) {
                hits.add(guess);
            }
        }
        assertThat(hits).as("a guess that the search confirms").isEmpty();
        // the real number itself, in the forms of AC-1.3, finds nobody either
        for (String full : List.of(digits, "+91" + digits, "0" + digits, "91" + digits)) {
            String body = mvc.perform(get("/api/v1/people").param("search", full).header("Authorization", committee.bearer()))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(body).as("search for the full number '%s'", full).doesNotContain("Secret Number");
        }
    }

    // ---- SEC-27 (Low, F-002 part fixed in F-003 T-6): a change of the flat label is recorded ----

    /** SEC-27 (turned round from knownGap_). BR-16 records every admin change of a person; the flat label alone writes a row too, with from and to. */
    @Test
    void aChangeOfTheFlatLabelAloneWritesAnAuditRowWithFromAndTo() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member owner = login.member(admin.society(), TestLogin.randomMobile(), "Flat Owner", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        int before = auditRows(owner.getId());
        mvc.perform(put("/api/v1/people/" + owner.getId()).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Flat Owner\",\"roles\":[\"OWNER\"],\"flatLabel\":\"Z-999\",\"version\":" + version(owner.getId()) + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.flatLabel").value("Z-999"));
        assertThat(auditRows(owner.getId())).as("audit rows after the flat label changed").isEqualTo(before + 1);
        String detail = jdbc.queryForObject("select detail::text from audit_log where target_id = ? and action = 'PERSON_CHANGED' order by occurred_at desc limit 1",
                String.class, owner.getId());
        assertThat(detail).contains("flatLabel").contains("A-101").contains("Z-999");
        // the same label again changes nothing and writes nothing
        mvc.perform(put("/api/v1/people/" + owner.getId()).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Flat Owner\",\"roles\":[\"OWNER\"],\"flatLabel\":\"Z-999\",\"version\":" + version(owner.getId()) + "}"))
                .andExpect(status().isOk());
        assertThat(auditRows(owner.getId())).isEqualTo(before + 1);
    }

    // ---- SEC-30 (Low, fixed in F-003 T-4): entity ids carried the server address and the order of creation ----

    /**
     * SEC-30 (tester's O-B10, turned round from knownGap_). {@code @UuidGenerator(style = TIME)} gave version-1 ids whose first
     * eight hex digits are the IPv4 address of the server and whose last part counts up. Now the ids are random (version 4):
     * 1,000 new ids all have version 4 and variant 2, and the first eight hex digits are not the same for all of them.
     */
    @Test
    void entityIdsAreRandomAndShowNothingOfTheServerOrTheTimeOfCreation() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        java.util.Set<String> firstParts = new java.util.HashSet<>();
        java.util.Set<UUID> ids = new java.util.HashSet<>();
        for (int i = 0; i < 1000; i++) {
            UUID id = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE).getId();
            assertThat(id.version()).isEqualTo(4);
            assertThat(id.variant()).isEqualTo(2);
            firstParts.add(id.toString().substring(0, 8));
            ids.add(id);
        }
        assertThat(ids).hasSize(1000);
        assertThat(firstParts.size()).as("different first parts among 1,000 ids").isGreaterThan(990);
    }

    // ---- protection: the neutral answer for a number of another society (E-4) ----

    /**
     * The answer for a number of another society is the same whatever the state of that person (active, deactivated,
     * invited, invite expired), on the invite and on the number change, and names nobody. So an admin learns one bit ("in
     * use somewhere", design E-4) and nothing about the other society.
     */
    @Test
    void theAnswerForANumberOfAnotherSocietyIsTheSameForEveryStateAndNamesNobody() throws Exception {
        LoggedIn blue = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member blueTarget = login.member(blue.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        LoggedIn green = login.active(Set.of(Role.SOCIETY_ADMIN));
        List<MobileNumber> numbers = new ArrayList<>();
        for (MemberStatus s : List.of(MemberStatus.ACTIVE, MemberStatus.DEACTIVATED, MemberStatus.INVITED)) {
            MobileNumber n = TestLogin.randomMobile();
            login.member(green.society(), n, "Green Secret", Set.of(Role.OWNER), s);
            numbers.add(n);
        }
        MobileNumber expired = TestLogin.randomMobile();
        Member exp = login.member(green.society(), expired, "Green Secret", Set.of(Role.OWNER), MemberStatus.INVITED);
        jdbc.update("update society_member set invite_expires_at = now() - interval '1 day' where id = ?", exp.getId());
        numbers.add(expired);
        numbers.add(green.member().getPerson().getMobile());
        for (MobileNumber n : numbers) {
            for (var request : List.of(
                    post("/api/v1/people").content("{\"name\":\"Probe\",\"mobile\":\"" + n.e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}"),
                    put("/api/v1/people/" + blueTarget.getId() + "/mobile").content("{\"mobile\":\"" + n.e164() + "\",\"version\":" + version(blueTarget.getId()) + "}"))) {
                String body = mvc.perform(request.header("Authorization", blue.bearer()).contentType(MediaType.APPLICATION_JSON))
                        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"))
                        .andExpect(jsonPath("$.existingPersonId").doesNotExist()).andExpect(jsonPath("$.existingName").doesNotExist())
                        .andReturn().getResponse().getContentAsString();
                assertThat(body).doesNotContain("Green Secret", green.society().getId().toString(), green.society().getName());
            }
        }
    }

    /** O-B6: the full-number search of a Committee member stays inside the own society. */
    @Test
    void aCommitteeMemberNeverFindsAPersonOfAnotherSocietyByTheFullNumberOrTheLastDigits() throws Exception {
        LoggedIn committee = login.active(Set.of(Role.COMMITTEE_MEMBER));
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber n = TestLogin.randomMobile();
        login.member(other.society(), n, "Elsewhere Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String digits = n.e164().substring(3);
        for (String search : List.of(digits, "0" + digits, n.e164(), digits.substring(6))) {
            mvc.perform(get("/api/v1/people").param("search", search).header("Authorization", committee.bearer()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.name=='Elsewhere Person')]").doesNotExist());
        }
    }
}
