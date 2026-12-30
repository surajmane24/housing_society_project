package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.MemberStatus;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * F-025 AC-3.5, 14.5 with the real sender and a mail server that misbehaves: at most three tries, only while the server certainly did not take the
 * mail, one line with the kind of error, and the same answer for the person. The pauses are short here (0, 20, 40 ms), one try ends after 1.5 s
 * (10 s in production).
 */
@ExtendWith(OutputCaptureExtension.class)
class LoginCodeSendIT extends AbstractIntegrationTest {

    private static final FakeSmtpServer SMTP = new FakeSmtpServer();

    static {
        try {
            SMTP.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void mail(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", () -> "127.0.0.1");
        registry.add("spring.mail.port", SMTP::port);
        registry.add("hsp.notification.email.sender", () -> "smtp");
        registry.add("hsp.test.real-mail-sender", () -> "true");
        registry.add("hsp.auth.send-try-timeout", () -> "1500ms");
    }

    @Autowired AuthApi api;
    @Autowired TestLogin login;

    @AfterEach
    void serverIsBack() throws Exception {
        SMTP.stop();
        SMTP.start();
        SMTP.mode(FakeSmtpServer.AfterData.ACCEPT);
    }

    private MobileNumber person() {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        return m;
    }

    private void ask(MobileNumber m) throws Exception {
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
    }

    private static List<String> lines(CapturedOutput output, MobileNumber m) {
        assertThat(output.getAll()).doesNotContain(m.e164().substring(3)).doesNotContain(TestPeople.emailOf(m));
        return output.getAll().lines().filter(l -> l.contains("login code could not be")).toList();
    }

    @Test
    void aWorkingServerGetsOneMail(CapturedOutput output) throws Exception {
        int before = SMTP.accepted();
        MobileNumber m = person();
        ask(m);
        assertThat(SMTP.accepted() - before).isEqualTo(1);
        assertThat(lines(output, m)).isEmpty();
    }

    @Test
    void aRefusedConnectionIsGivenUpWithOneLine(CapturedOutput output) throws Exception {
        SMTP.stop();
        MobileNumber m = person();
        ask(m);
        assertThat(lines(output, m)).singleElement().asString().endsWith("A login code could not be sent (NO_CONNECTION)");
    }

    /** 451 after the data: the server says it did not take the mail, so it is tried again, three times in all. */
    @Test
    void aBusyServerIsAskedThreeTimes(CapturedOutput output) throws Exception {
        SMTP.mode(FakeSmtpServer.AfterData.BUSY);
        int before = SMTP.dataReceived();
        MobileNumber m = person();
        ask(m);
        assertThat(SMTP.dataReceived() - before).isEqualTo(3);
        assertThat(lines(output, m)).singleElement().asString().endsWith("A login code could not be sent (PROVIDER_BUSY)");
    }

    /** The server has the whole mail and does not answer: it may have been delivered, so it is never sent again. */
    @Test
    void aSilentServerGetsTheMailOnce(CapturedOutput output) throws Exception {
        SMTP.mode(FakeSmtpServer.AfterData.SILENT);
        int before = SMTP.dataReceived();
        MobileNumber m = person();
        long start = System.nanoTime();
        ask(m);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(8));
        assertThat(SMTP.dataReceived() - before).isEqualTo(1);
        assertThat(lines(output, m)).singleElement().asString().endsWith("A login code could not be sent (TIMEOUT)");
    }
}
