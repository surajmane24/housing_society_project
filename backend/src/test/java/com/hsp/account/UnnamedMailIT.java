package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

/**
 * B-097 (D-11, D-21, D-33): a mail names the person only at an address he confirmed. An address that somebody typed can belong to a stranger. The society stays
 * in every mail. The texts of the login code are in {@code LoginCodeMailTest} and {@code LoginCodeMailpitIT}.
 */
class UnnamedMailIT extends AccountTestBase {

    private static final String NAME = "Zubeda Longname";

    private LoggedIn person(LoggedIn admin, String language, boolean confirmed) {
        Member m = login.member(admin.society(), TestLogin.randomMobile(), NAME, Set.of(Role.OWNER), MemberStatus.ACTIVE);
        owner.update("update person set language = ?, email_confirmed_at = case when ? then now() end where id = ?", language, confirmed, m.getPersonId());
        LoggedIn in = login.login(m, "WEB");
        return new LoggedIn(admin.society(), m.getPerson(), m, in.sessionId(), in.bearer());
    }

    private void mail(String address, String type, LoggedIn person, boolean named) {
        assertThat(mailsTo(address, type)).as(type).isNotEmpty().allSatisfy(m -> {
            assertThat((m.title() + m.body()).contains(NAME)).as(type + " names the person").isEqualTo(named);
            assertThat(m.body()).contains(person.society().getName()).doesNotContain(person.person().getMobile().e164().substring(3)).doesNotContain("{");
        });
    }

    /** What is stored of the mail (for the delivery list of the committee) is the same text, so no name either. */
    private void stored(LoggedIn person, String type, boolean named) {
        assertThat(owner.queryForList("select coalesce(d.title, '') || coalesce(d.body, '') from delivery d join notification n on n.id = d.notification_id"
                + " where d.recipient_member_id = ? and n.type = ?", String.class, person.member().getId(), type))
                .as(type).isNotEmpty().allSatisfy(text -> assertThat(text.contains(NAME)).isEqualTo(named));
    }

    /** The own change: the code to the address of today by its state, the code to the new one never, and afterwards the new one is confirmed. */
    @ParameterizedTest
    @ValueSource(strings = {"en,true", "en,false", "hi,true", "hi,false", "mr,true", "mr,false"})
    void theOwnChange(String languageAndConfirmed) throws Exception {
        String[] given = languageAndConfirmed.split(",");
        boolean confirmed = Boolean.parseBoolean(given[1]);
        LoggedIn me = person(login.active(Set.of(Role.SOCIETY_ADMIN)), given[0], confirmed);
        String old = addressOf(me);
        String address = fresh("own");
        finish(me, address, upToTheNewCode(me, address)).andExpect(status().isOk());
        mail(old, CURRENT, me, confirmed);
        mail(address, NEW, me, false);
        mail(old, "LOGIN_EMAIL_CHANGED_OLD", me, confirmed);
        mail(address, "LOGIN_EMAIL_CHANGED_NEW", me, true); // he read a code there a moment ago
        stored(me, "LOGIN_EMAIL_CHANGED_OLD", confirmed);
    }

    /** The change by a Society Admin: he typed the new address, so it is confirmed only by the first login; that login brings the name back. */
    @ParameterizedTest
    @ValueSource(strings = {"en", "hi", "mr"})
    void theChangeByAnAdmin(String language) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (boolean confirmed : new boolean[] {true, false}) {
            LoggedIn person = person(admin, language, confirmed);
            String old = addressOf(person);
            String address = fresh("typed");
            adminSets(admin, person, address).andExpect(status().isOk());
            mail(old, "LOGIN_EMAIL_CHANGED_OLD", person, confirmed);
            mail(address, "LOGIN_EMAIL_CHANGED_NEW", person, false);
            stored(person, "LOGIN_EMAIL_CHANGED_NEW", false);

            auth.requestCode(person.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
            assertThat(loginCodes.mailsTo(address)).singleElement().satisfies(m -> {
                assertThat(m.personName()).isNull();
                assertThat(m.societyName()).isEqualTo(person.society().getName());
            });
            auth.login(person.person().getMobile(), loginCodes.lastCodeTo(address).orElseThrow(), "WEB").andExpect(status().isOk());
            clock.advance(java.time.Duration.ofMinutes(2));
            auth.requestCode(person.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
            assertThat(loginCodes.mailsTo(address).getLast().personName()).isEqualTo(NAME);
            clock.reset();
        }
    }

    /** D-11: a name that looks like a web address is saved as typed, and is in no mail to the address of the invite. */
    @Test
    void aNameLikeAWebAddressIsSavedAndNotMailed() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String name = "www.example.in Sharma";
        var mobile = TestLogin.randomMobile();
        String address = fresh("invited");
        mvc.perform(post("/api/v1/people").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\",\"email\":\"" + address + "\",\"mobile\":\"" + mobile.e164() + "\",\"roles\":[\"TREASURER\"]}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value(name));
        auth.requestCode(mobile, TestLogin.randomAddress()).andExpect(status().isAccepted());
        assertThat(loginCodes.mailsTo(address)).singleElement().satisfies(m -> assertThat(m.personName()).isNull());
    }

    /** AC-B097.3: two people share a mailbox and the mails name nobody: a code works only with its own number and on its own screen. */
    @Test
    void twoPeopleOnOneMailbox() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn one = person(admin, "en", false);
        LoggedIn two = person(admin, "en", false);
        String shared = fresh("family");
        owner.update("update person set email = ? where id in (?, ?)", shared, one.person().getId(), two.person().getId());
        auth.requestCode(one.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        auth.requestCode(two.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        assertThat(loginCodes.mailsTo(shared)).hasSize(2).allSatisfy(m -> assertThat(m.personName()).isNull());
        String codeOfOne = loginCodes.mailsTo(shared).get(0).code();
        String codeOfTwo = loginCodes.mailsTo(shared).get(1).code();
        if (!codeOfOne.equals(codeOfTwo)) { // one time in a million they are the same
            auth.login(two.person().getMobile(), codeOfOne, "WEB").andExpect(status().isBadRequest());
        }
        auth.login(two.person().getMobile(), codeOfTwo, "WEB").andExpect(status().isOk());
        auth.login(one.person().getMobile(), codeOfOne, "WEB").andExpect(status().isOk());

        // the code of an address change is not a login code, and belongs to one person
        owner.update("update person set email_confirmed_at = null where id in (?, ?)", one.person().getId(), two.person().getId());
        start(one).andExpect(status().isOk());
        String change = codeTo(shared, CURRENT);
        start(two).andExpect(status().isOk());
        String other = codeTo(shared, CURRENT);
        if (!change.equals(other)) {
            prove(two, change).andExpect(status().isBadRequest());
        }
        prove(one, change).andExpect(status().isOk());
    }
}
