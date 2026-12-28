package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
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
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

/**
 * F-025 AC-3.1, 3.2, 3.7, 3.8, 5.1, 15.6: the whole path with the real sender and a real Mailpit. The code is read at the registered address of the
 * person and logs him in. Was {@code MailCatcherIT} (F-002 AC-8.5), whose address made from the number no longer exists.
 */
@ExtendWith(OutputCaptureExtension.class)
class LoginCodeMailpitIT extends MailpitSupport {

    @DynamicPropertySource
    static void realSender(DynamicPropertyRegistry registry) {
        registry.add("hsp.test.real-mail-sender", () -> "true");
    }

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    @ParameterizedTest
    @CsvSource({"en,Your HSP login code,is the HSP login code for,is your HSP login code at", "hi,आपका HSP लॉगिन कोड,HSP लॉगिन कोड,के लिए आपका HSP लॉगिन कोड है",
            "mr,तुमचा HSP लॉगिन कोड,HSP लॉगिन कोड,साठी तुमचा HSP लॉगिन कोड आहे"})
    void theCodeCanBeReadAtTheRegisteredAddressAndLogsThePersonIn(String language, String subject, String text, String unnamed) throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        var society = login.society();
        Member member = login.member(society, m, "Asha <b>Test</b>", Set.of(Role.OWNER), MemberStatus.INVITED);
        owner.update("update person set language = ?, email_confirmed_at = now() where id = ?", language, member.getPersonId());
        // B-097: the same person, but nobody has confirmed the address yet
        MobileNumber other = TestLogin.randomMobile();
        Member invited = login.member(society, other, "Binu <b>Test</b>", Set.of(Role.OWNER), MemberStatus.INVITED);
        owner.update("update person set language = ? where id = ?", language, invited.getPersonId());
        api.requestCode(other, TestLogin.randomAddress()).andExpect(status().isAccepted());
        JsonNode toUnconfirmed = mailsTo(TestPeople.emailOf(other), 5000).getFirst();
        assertThat(toUnconfirmed.get("Text").asString()).contains(unnamed).contains(society.getName()).doesNotContain("Binu");
        assertThat(toUnconfirmed.get("HTML").asString()).contains(unnamed).doesNotContain("Binu");
        assertThat(toUnconfirmed.get("Subject").asString()).isEqualTo(subject);
        api.login(other, codeIn(toUnconfirmed.get("Text").asString()), "WEB").andExpect(status().isOk());
        assertThat(owner.queryForObject("select email_confirmed_at is not null from person where id = ?", Boolean.class, invited.getPersonId())).isTrue();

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

        api.login(m, codeIn(body), "WEB").andExpect(status().isOk());
    }

    private static String codeIn(String text) {
        var code = Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])").matcher(text);
        assertThat(code.find()).isTrue();
        return code.group();
    }

    /** AC-14.2: the mail program library can write the whole mail and the talk with the server; it must not, at any level of the log. */
    @Test
    void nothingOfTheMailIsInTheLogAtTrace(CapturedOutput output) throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        Level before = root.getLevel();
        int start = output.getAll().length();
        root.setLevel(Level.TRACE);
        String mail;
        try {
            api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
            mail = mailsTo(TestPeople.emailOf(m), 5000).get(0).get("Text").asString();
        } finally {
            root.setLevel(before);
        }
        var code = Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])").matcher(mail);
        assertThat(code.find()).isTrue();
        String log = output.getAll().substring(start);
        assertThat(log).contains("TRACE");
        assertThat(log.lines().filter(l -> l.contains(TestPeople.emailOf(m)) || l.contains(code.group() + " is"))).isEmpty();
    }

    @Test
    void anUnknownNumberSendsNothing() throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        assertThat(noMailTo(TestPeople.emailOf(m))).isTrue();
    }
}
