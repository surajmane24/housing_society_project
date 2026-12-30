package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hsp.auth.service.LoginCodeMail;
import com.hsp.auth.service.LoginCodeSender.Outcome;
import com.hsp.auth.service.LoginCodeSender.Result;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.email.EmailComposer.Composed;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.notification.template.TemplateException;
import com.hsp.notification.template.TemplateRenderer;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.net.ConnectException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.eclipse.angus.mail.util.MailConnectException;
import org.eclipse.angus.mail.util.SocketConnectException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;

/** F-025 AC-3.2, 3.8, 11.4, 14.5, 14.7, 15.6: the text of the code mail, hostile names in it, and what the sender does with an error. */
@ExtendWith(OutputCaptureExtension.class)
class LoginCodeMailTest {

    private final JavaMailSender javaMail = mock(JavaMailSender.class);

    private EmailLoginCodeSender sender(String approvedLanguages) {
        return sender(approvedLanguages, List.of());
    }

    private EmailLoginCodeSender sender(String approvedLanguages, List<String> unapprovedBundles) {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(javaMail);
        when(javaMail.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        SmtpMail smtp = new SmtpMail(provider, new NotificationEmailProperties(true, "no-reply@example.in", null),
                new MockEnvironment().withProperty("spring.mail.host", "smtp.example.in"));
        return new EmailLoginCodeSender(smtp, new TemplateRenderer(new TemplateCatalogue(new NotificationCatalogue(List.of(), List.of()),
                List.of("notifications", "notifications-f025", "notifications-p1"), List.of(approvedLanguages.split(",")), unapprovedBundles)));
    }

    private static LoginCodeMail mail(String name, String society, String language) {
        return new LoginCodeMail("asha.p@example.in", name, society, UUID.randomUUID(), language, "482913", Duration.ofMinutes(10));
    }

    @Test
    void theMailHoldsTheCodeTheNamesAndTheWarningsAndNothingElse() {
        Composed mail = sender("en").compose(mail("Asha Patil", "Green Park", "en"));
        assertThat(mail.fromName()).isEqualTo("Green Park via HSP");
        assertThat(mail.subject()).isEqualTo("Your HSP login code");
        assertThat(mail.text()).isEqualTo("""
                482913 is the HSP login code for Asha Patil at Green Park. Valid for 10 minutes.

                Do not share it. HSP and your committee never ask for it.

                If you did not ask for it, do nothing.

                --\s
                You get this e-mail because somebody asked for an HSP login code with your mobile number.
                """);
        assertThat(mail.html()).contains("482913 is the HSP login code for Asha Patil at Green Park.").doesNotContain("<a ").doesNotContain("href")
                .doesNotContain("http").doesNotContain("<img");
    }

    @ParameterizedTest
    @CsvSource({"en,Your HSP login code,Valid for 10 minutes", "hi,आपका HSP लॉगिन कोड,10 मिनट तक मान्य", "mr,तुमचा HSP लॉगिन कोड,10 मिनिटे वैध"})
    void everyLanguageHasTheSameParts(String language, String subject, String validity) {
        Composed mail = sender("en,hi,mr").compose(mail("आशा पाटील", "ग्रीन पार्क", language));
        assertThat(mail.subject()).isEqualTo(subject);
        for (String part : List.of(mail.text(), mail.html())) {
            assertThat(part).contains("482913").contains("आशा पाटील").contains("ग्रीन पार्क").contains(validity).doesNotContain("{").doesNotContain("http");
        }
        assertThat(mail.text().lines().filter(l -> !l.isBlank())).as("code, two warnings, sign, reason").hasSize(5);
    }

    /** B-097: to an address the person has not confirmed the same mail without his name. */
    @ParameterizedTest
    @CsvSource({"en,482913 is your HSP login code at Green Park. Valid for 10 minutes.", "hi,482913 Green Park के लिए आपका HSP लॉगिन कोड है। 10 मिनट तक मान्य।",
            "mr,482913 हा Green Park साठी तुमचा HSP लॉगिन कोड आहे. 10 मिनिटे वैध."})
    void withoutANameTheMailHasTheSameParts(String language, String first) {
        Composed mail = sender("en,hi,mr").compose(mail(null, "Green Park", language));
        Composed named = sender("en,hi,mr").compose(mail("Asha", "Green Park", language));
        assertThat(mail.subject()).isEqualTo(named.subject());
        assertThat(mail.text().lines().findFirst()).contains(first);
        assertThat(mail.text().lines().skip(1)).containsExactlyElementsOf(named.text().lines().skip(1).toList());
        assertThat(mail.html()).contains(first).doesNotContain("null").doesNotContain("{");
        // one language in one mail, also when only the new texts are drafts
        assertThat(sender("en,hi,mr", List.of("notifications-p1")).compose(mail(null, "Green Park", language)).text())
                .isEqualTo(sender("en").compose(mail(null, "Green Park", "en")).text());
    }

    /** AC-3.8: a language whose texts are not approved, and a person without a language, get English. */
    @Test
    void anotherLanguageIsEnglish() {
        assertThat(sender("en").compose(mail("Asha", "Green Park", "mr")).subject()).isEqualTo("Your HSP login code");
        assertThat(sender("en,hi,mr").compose(mail("Asha", "Green Park", "fr")).subject()).isEqualTo("Your HSP login code");
    }

    /** AC-3.8, Q19, with the values of application.yml: until the product owner approves the texts every code mail is English; then it is not. */
    @ParameterizedTest
    @ValueSource(strings = {"hi", "mr"})
    void aDraftIsNotSentUntilItIsApproved(String language) throws Exception {
        PropertySource<?> settings = new YamlPropertySourceLoader().load("application.yml", new ClassPathResource("application.yml")).getFirst();
        MockEnvironment env = new MockEnvironment();
        env.getPropertySources().addLast(settings);
        String languages = env.getProperty("hsp.notification.approved-languages");
        LoginCodeMail mail = mail("Asha", "Green Park", language);
        Composed unapproved = sender(languages, List.of(env.getProperty("hsp.notification.unapproved-bundles").split(","))).compose(mail);
        assertThat(languages).contains(language);
        assertThat(unapproved.subject()).isEqualTo("Your HSP login code");
        assertThat(unapproved.text()).isEqualTo(sender("en").compose(mail).text());
        env.setProperty("HSP_NOTIFICATION_UNAPPROVED_BUNDLES", "");
        Composed approved = sender(languages, List.of(env.getProperty("hsp.notification.unapproved-bundles").split(","))).compose(mail);
        assertThat(approved.subject()).isNotEqualTo("Your HSP login code");
    }

    /** AC-15.6, AC-3.2: a name can neither change the layout, nor add a link or another recipient, nor bring in a Placeholder or a second code. */
    @ParameterizedTest
    @ValueSource(strings = {"<a href=\"https://evil.example\">Asha</a>", "Asha\r\nBcc: x@evil.example\r\n\r\n111111 is the code", "Asha \"O'Neil\" & Co", "{code} {society}",
            "Asha\u202Egnirts\u200B", "$1 \\ $0"})
    void aHostileNameStaysText(String hostile) {
        for (Composed mail : List.of(sender("en").compose(mail(hostile, "Green Park", "en")), sender("en").compose(mail("Asha", hostile, "en")))) {
            assertThat(mail.subject()).isEqualTo("Your HSP login code");
            assertThat(mail.fromName()).doesNotContain("\n").doesNotContain("\r").doesNotContain("\u202E");
            assertThat(mail.html()).doesNotContain("<a ").doesNotContain("href=\"");
            assertThat(mail.text().lines().filter(l -> !l.isBlank())).as("no new line").hasSize(5);
            assertThat(mail.text()).doesNotContain("\u202E").doesNotContain("\u200B");
            assertThat(mail.text().split("482913", -1)).as("the code stands there once").hasSize(2);
        }
    }

    @Test
    void oneMailToTheOneAddress(CapturedOutput output) throws Exception {
        assertThat(sender("en").send(mail("Asha", "Green Park", "en"))).isEqualTo(Result.OK);
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(javaMail).send(sent.capture());
        MimeMessage mime = sent.getValue();
        assertThat(mime.getAllRecipients()).containsExactly(new InternetAddress("asha.p@example.in"));
        assertThat(mime.getFrom()[0]).isEqualTo(new InternetAddress("no-reply@example.in"));
        assertThat(mime.getHeader("Reply-To")).isNull();
        assertThat(output.getAll()).doesNotContain("482913").doesNotContain("asha.p");
    }

    /** AC-14.5: only the kind of error leaves the sender, and it writes no line itself. */
    @Test
    void anErrorComesBackAsItsKind(CapturedOutput output) {
        EmailLoginCodeSender sender = sender("en");
        doThrow(new MailSendException("to asha.p@example.in", new MailConnectException(
                new SocketConnectException("refused", new ConnectException("refused"), "smtp.example.in", 587, 5000)))).when(javaMail).send(any(MimeMessage.class));
        assertThat(sender.send(mail("Asha", "Green Park", "en"))).isEqualTo(new Result(Outcome.TEMPORARY, "NO_CONNECTION"));
        doThrow(new MailSendException("to asha.p@example.in")).when(javaMail).send(any(MimeMessage.class));
        assertThat(sender.send(mail("Asha", "Green Park", "en"))).isEqualTo(new Result(Outcome.FAILED, "PROVIDER_ERROR"));
        assertThat(output.getAll()).doesNotContain("asha.p").doesNotContain("482913");
    }

    @Test
    void aMissingTextOrValueIsAnError() {
        TemplateRenderer texts = new TemplateRenderer(new TemplateCatalogue(new NotificationCatalogue(List.of(), List.of()), List.of("notifications", "notifications-f025", "notifications-p1"), List.of("en"), List.of()));
        assertThatThrownBy(() -> texts.plainText("logincode.nothing", "en", Map.of())).isInstanceOf(TemplateException.class);
        assertThatThrownBy(() -> texts.plainText("logincode.body", "en", Map.of("code", "482913"))).isInstanceOf(TemplateException.class)
                .hasMessageNotContaining("482913");
    }
}
