package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.MemberStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** F-025 AC-16.5: an address of a person of another society cannot be set, changed, read or found, also with the known id. The sharing rules: {@code SharingRulesIT}. */
class OtherSocietyIT extends AccountTestBase {

    private LoggedIn admin;
    private LoggedIn stranger;
    private LoggedIn withoutAddress;

    @BeforeEach
    void twoSocieties() {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn adminOfB = login.active(Set.of(Role.SOCIETY_ADMIN));
        stranger = named(adminOfB, "Zubeda Farwick");
        withoutAddress = named(adminOfB, "Zubeda Hollow");
        TestPeople.withoutAddress(owner, withoutAddress.person().getId());
    }

    private LoggedIn named(LoggedIn adminOfB, String name) {
        return login.login(login.member(adminOfB.society(), TestLogin.randomMobile(), name, Set.of(Role.OWNER), MemberStatus.ACTIVE), "WEB");
    }

    private ResultActions read(LoggedIn who, String path) throws Exception {
        return mvc.perform(get("/api/v1/people" + path).header("Authorization", who.bearer()));
    }

    private static String neutral(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getStatus() + r.andReturn().getResponse().getContentAsString().replaceAll("[0-9a-f]{8}-[0-9a-f-]{27}", "ID")
                .replaceAll("\"requestId\":\"[^\"]*\"", "R");
    }

    @Test
    void anAddressOfAnotherSocietyCannotBeSetOrChanged() throws Exception {
        for (LoggedIn target : List.of(stranger, withoutAddress)) {
            String before = storedAddress(target);
            String known = neutral(adminSets(admin, target, fresh("grab")).andExpect(status().isNotFound()));
            assertThat(known).as("like an id that does not exist").isEqualTo(neutral(adminSets(admin, UUID.randomUUID(), fresh("grab"), 0)));
            assertThat(storedAddress(target)).isEqualTo(before);
            me(target).andExpect(status().isOk()); // his session goes on
            assertThat(audits(target, "EMAIL_CHANGED")).isEmpty();
            assertThat(audits(target, "EMAIL_SET")).isEmpty();
        }
        assertThat(email.calls()).as("nobody is told anything").isEmpty();
    }

    @Test
    void anAddressOfAnotherSocietyCannotBeReadOrFound() throws Exception {
        for (Role role : List.of(Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER)) {
            LoggedIn who = login.active(admin.society(), Set.of(role));
            assertThat(neutral(read(who, "/" + stranger.member().getId()).andExpect(status().isNotFound()))).isEqualTo(neutral(read(who, "/" + UUID.randomUUID())));
            for (String filter : List.of("?emailState=MISSING", "?search=Zubeda", "?emailState=NOT_CONFIRMED&search=Zubeda", "?emailState=MISSING&search=Hollow")) {
                read(who, filter).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0));
            }
        }
        read(admin, "/email-summary").andExpect(jsonPath("$.cannotLogIn").value(0));
    }

    /** The flat forms take a known id of the own society only, so no address of another one is shown there either. */
    @Test
    void aPersonOfAnotherSocietyCannotBeLinkedToAFlat() throws Exception {
        FlatApi flats = new FlatApi(mvc);
        String flat = flats.flat(admin, flats.wing(admin, "A"), "1");
        String answer = flats.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(stranger.member().getId()) + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":"
                + flats.flatVersion(admin, flat) + "}").andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertThat(answer).doesNotContain("@").doesNotContain("Zubeda");
    }
}
