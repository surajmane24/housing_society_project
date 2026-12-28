package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-025 AC-15.6 for the two mails about a changed address, as the mail server shows them; the login code is in {@link LoginCodeMailpitIT}. */
class AddressChangedMailpitIT extends MailpitSupport {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();
    private static final String NAME = "Asha <a href=\"https://evil.example\">Test</a> \"O'Hara\" & Co";

    @ParameterizedTest
    @CsvSource({"en,Your HSP login e-mail address was changed,This is now your HSP login e-mail address", "hi,आपका HSP लॉगिन ई-मेल पता बदला गया,अब यह आपका HSP लॉगिन ई-मेल पता है",
        "mr,तुमचा HSP लॉगिन ई-मेल पत्ता बदलला गेला,आता हा तुमचा HSP लॉगिन ई-मेल पत्ता आहे"})
    void bothMailboxesAreTold(String language, String oldSubject, String newSubject) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member person = login.member(admin.society(), TestLogin.randomMobile(), NAME, Set.of(Role.OWNER), MemberStatus.ACTIVE);
        owner.update("update person set language = ?, email_confirmed_at = now() where id = ?", language, person.getPersonId());
        String before = TestPeople.emailOf(person.getPerson().getMobile());
        String after = "after" + UUID.randomUUID().toString().substring(0, 12) + "@example.in";
        mvc.perform(put("/api/v1/people/" + person.getId() + "/login-email").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + after + "\",\"version\":" + person.getVersion() + ",\"confirmed\":true}")).andExpect(status().isOk());

        // B-097: the old address was confirmed, the new one was only typed by the admin
        check(before, after, oldSubject, person, admin.society().getName(), true);
        check(after, before, newSubject, person, admin.society().getName(), false);
    }

    private void check(String address, String other, String subject, Member person, String society, boolean named) throws Exception {
        List<JsonNode> mails = mailsTo(address, 10_000);
        assertThat(mails).hasSize(1);
        JsonNode mail = mails.getFirst();
        String text = mail.get("Text").asString();
        String html = mail.get("HTML").asString();
        String number = person.getPerson().getMobile().e164().substring(3);
        assertThat(mail.get("Subject").asString()).isEqualTo(subject);
        assertThat(mail.get("To")).hasSize(1);
        assertThat(mail.get("Cc")).isEmpty();
        assertThat(mail.get("Bcc")).isEmpty();
        assertThat(text.contains(NAME)).isEqualTo(named);
        assertThat(text).contains(society).doesNotContain(other).doesNotContain(number).doesNotContain("{");
        // the name cannot change the layout or add a link
        assertThat(html.contains("Asha &lt;a href=")).isEqualTo(named);
        assertThat(html).doesNotContain("evil.example\"").contains(society).doesNotContain(other).doesNotContain(number);
        assertThat(html.split("<a ", -1)).as("the only link is the one of HSP to the own profile").hasSize(2);
        assertThat(html).contains("<a href=\"http://localhost:3000/profile\">");
    }
}
