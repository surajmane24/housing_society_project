package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

/**
 * F-025 AC-3.1, 3.2, 3.7, 3.8, 5.1, 15.6: the whole path with the real sender and a real Mailpit. The code is read at the registered address of the
 * person and logs him in. Was {@code MailCatcherIT} (F-002 AC-8.5), whose address made from the number no longer exists.
 */
class LoginCodeMailpitIT extends MailpitSupport {

    @DynamicPropertySource
    static void realSender(DynamicPropertyRegistry registry) {
        registry.add("hsp.test.real-mail-sender", () -> "true");
    }

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    @ParameterizedTest
    @CsvSource({"en,Your HSP login code,is the HSP login code for", "hi,आपका HSP लॉगिन कोड,HSP लॉगिन कोड", "mr,तुमचा HSP लॉगिन कोड,HSP लॉगिन कोड"})
    void theCodeCanBeReadAtTheRegisteredAddressAndLogsThePersonIn(String language, String subject, String text) throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        var society = login.society();
        Member member = login.member(society, m, "Asha <b>Test</b>", Set.of(Role.OWNER), MemberStatus.INVITED);
        owner.update("update person set language = ? where id = ?", language, member.getPersonId());
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());

        List<JsonNode> mails = mailsTo(TestPeople.emailOf(m), 5000);
        assertThat(mails).hasSize(1);
        JsonNode mail = mails.get(0);
        String body = mail.get("Text").asString();
        assertThat(mail.get("Subject").asString()).isEqualTo(subject);
        assertThat(mail.get("From").get("Name").asString()).isEqualTo(society.getName() + " via HSP");
        assertThat(mail.get("To")).hasSize(1);
        assertThat(mail.get("Cc")).isEmpty();
        assertThat(mail.get("Bcc")).isEmpty();
        assertThat(mail.get("ReplyTo")).isEmpty();
        assertThat(body).contains(text).contains("Asha <b>Test</b>").contains(society.getName()).doesNotContain("http").doesNotContain(m.e164().substring(3));
        assertThat(mail.get("HTML").asString()).contains("Asha &lt;b&gt;Test&lt;/b&gt;").doesNotContain("<a ").doesNotContain(m.e164().substring(3));

        var code = java.util.regex.Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])").matcher(body);
        assertThat(code.find()).isTrue();
        api.login(m, code.group(), "WEB").andExpect(status().isOk());
        assertThat(owner.queryForObject("select email_confirmed_at is not null from person where id = ?", Boolean.class, member.getPersonId())).isTrue();
    }

    @Test
    void anUnknownNumberSendsNothing() throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        assertThat(noMailTo(TestPeople.emailOf(m))).isTrue();
    }
}
