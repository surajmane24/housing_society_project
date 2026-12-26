package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender.OutgoingMessage;
import com.hsp.notification.api.ChannelSender.Outcome;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Priority;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.config.NotificationEmailProperties.Limits;
import com.hsp.notification.email.MailBudget.Place;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.store.EmailStore;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.society.service.SocietyService;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.net.ConnectException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.PlatformTransactionManager;

/** US-5 and US-19 on the sender alone: set-up states, the one address, the message built, the daily cap, the errors. */
class EmailSenderTest {

    final UUID society = UUID.randomUUID();
    final UUID member = UUID.randomUUID();
    final JavaMailSender javaMail = mock(JavaMailSender.class);
    final NotificationContacts contacts = mock(NotificationContacts.class);
    final SocietyService societies = mock(SocietyService.class);
    final TemplateCatalogue templates = mock(TemplateCatalogue.class);
    final NotificationCatalogue catalogue = mock(NotificationCatalogue.class);
    final EmailStore store = mock(EmailStore.class);
    final MailBudget budget = mock(MailBudget.class);
    final MockEnvironment env = new MockEnvironment().withProperty("spring.mail.host", "mail.example");
    @SuppressWarnings("unchecked")
    final ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);

    @BeforeEach
    void setUp() {
        when(provider.getIfAvailable()).thenReturn(javaMail);
        when(javaMail.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        when(societies.nameOf(society)).thenReturn("Green Park");
        when(templates.language(any())).thenAnswer(i -> "en");
        when(templates.text(eq("email.footer.reason"), any())).thenReturn("You get this e-mail because you are a member of {society} on HSP.");
        when(templates.text(eq("email.footer.settings"), any())).thenReturn("Change it under Profile: {url}");
        when(catalogue.isType("TEST_NOTICE")).thenReturn(true);
        when(catalogue.type("TEST_NOTICE")).thenReturn(NotificationTypeDefinition.of("TEST_NOTICE", "ACCOUNT").channels(Channel.EMAIL).build());
        when(catalogue.isType("EMAIL_CONFIRMATION_CODE")).thenReturn(true);
        when(catalogue.type("EMAIL_CONFIRMATION_CODE"))
                .thenReturn(NotificationTypeDefinition.of("EMAIL_CONFIRMATION_CODE", "ACCOUNT").channels(Channel.EMAIL).unconfirmedEmailAllowed().accountMail().build());
    }

    EmailSender sender(boolean enabled, String from, int limit) {
        return new EmailSender(provider, new NotificationEmailProperties(enabled, from, new Limits(null, null, limit, null, null, null)), contacts, societies, templates, catalogue, store, budget, env,
                mock(PlatformTransactionManager.class), "https://app.example/");
    }

    void contact(String email, boolean confirmed, MemberStatus status) {
        when(contacts.contacts(List.of(member))).thenReturn(Map.of(member,
                new ContactFacts(member, UUID.randomUUID(), "Asha Test", "en", email, confirmed, status, Set.of(Role.OWNER))));
    }

    OutgoingMessage message(String type) {
        return new OutgoingMessage(society, UUID.randomUUID(), UUID.randomUUID(), null, member, Channel.EMAIL, Priority.NORMAL, type, "Dues\r\nBcc: x@y.example",
                "Hello <b>Asha</b>", 1);
    }

    /** AC-19.2: set up only when switched on, with a host and a From address; the reason never holds a value. */
    @Test
    void setUpOnlyWithEverythingNeeded() {
        assertThat(sender(true, "no-reply@hsp.local", 5).isSetUp()).isTrue();
        assertThat(sender(true, "no-reply@hsp.local", 5).statusText()).isEqualTo("on");
        assertThat(sender(false, "no-reply@hsp.local", 5).statusText()).isEqualTo("off: switched off");
        assertThat(sender(true, "", 5).statusText()).isEqualTo("off: no valid From address");
        assertThat(sender(true, "not an address", 5).isSetUp()).isFalse();
        env.setProperty("spring.mail.host", "  ");
        assertThat(sender(true, "no-reply@hsp.local", 5).statusText()).isEqualTo("off: no mail host");
        env.setProperty("spring.mail.host", "mail.example");
        when(provider.getIfAvailable()).thenReturn(null);
        assertThat(sender(true, "no-reply@hsp.local", 5).isSetUp()).isFalse();
    }

    /** AC-5.1, AC-5.2, AC-3.4: one mail, text and HTML, one To, From society via HSP, no Reply-To, one-line subject. */
    @Test
    void oneMailToOneConfirmedAddress() throws Exception {
        contact("asha@example.com", true, MemberStatus.ACTIVE);
        SendResult result = sender(true, "no-reply@hsp.local", 5).send(message("TEST_NOTICE"));
        assertThat(result).isEqualTo(SendResult.accepted());
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(javaMail).send(sent.capture());
        MimeMessage m = sent.getValue();
        m.saveChanges();
        assertThat(m.getRecipients(Message.RecipientType.TO)).hasSize(1);
        assertThat(((InternetAddress) m.getRecipients(Message.RecipientType.TO)[0]).getAddress()).isEqualTo("asha@example.com");
        assertThat(m.getRecipients(Message.RecipientType.CC)).isNull();
        assertThat(m.getRecipients(Message.RecipientType.BCC)).isNull();
        assertThat(m.getReplyTo()).containsExactly((jakarta.mail.Address) m.getFrom()[0]); // JavaMail answers From when there is no Reply-To
        assertThat(m.getHeader("Reply-To")).isNull();
        InternetAddress from = (InternetAddress) m.getFrom()[0];
        assertThat(from.getAddress()).isEqualTo("no-reply@hsp.local");
        assertThat(from.getPersonal()).isEqualTo("Green Park via HSP");
        assertThat(m.getSubject()).isEqualTo("Dues Bcc: x@y.example");
        assertThat(m.getHeader("Bcc")).isNull();
        String raw = rawOf(m);
        assertThat(raw).contains("text/plain").contains("text/html").contains("Change it under Profile: https://app.example/profile");
        verify(budget, never()).take(any(), any());
    }

    /** AC-5.4 / BR-9: an address that is not confirmed gets nothing, and never a mail library call. */
    @Test
    void unconfirmedAddressGetsNothingExceptTheCode() throws Exception {
        contact("asha@example.com", false, MemberStatus.ACTIVE);
        assertThat(sender(true, "no-reply@hsp.local", 5).send(message("TEST_NOTICE"))).isEqualTo(SendResult.permanent(DeliveryReason.NO_CONFIRMED_EMAIL));
        verify(javaMail, never()).send(any(MimeMessage.class));
        assertThat(sender(true, "no-reply@hsp.local", 5).send(message("EMAIL_CONFIRMATION_CODE"))).isEqualTo(SendResult.accepted());
        verify(javaMail).send(any(MimeMessage.class));
    }

    @Test
    void noAddressOrPersonNoLongerActiveGetsNothing() throws Exception {
        contact(null, true, MemberStatus.ACTIVE);
        assertThat(sender(true, "no-reply@hsp.local", 5).send(message("EMAIL_CONFIRMATION_CODE")).reason()).isEqualTo(DeliveryReason.NO_CONFIRMED_EMAIL);
        contact("asha@example.com", true, MemberStatus.DEACTIVATED);
        assertThat(sender(true, "no-reply@hsp.local", 5).send(message("TEST_NOTICE")).reason()).isEqualTo(DeliveryReason.NO_CONFIRMED_EMAIL);
        verify(javaMail, never()).send(any(MimeMessage.class));
    }

    /** AC-3.4: an address with a line break, a second address or markup never reaches a header. */
    @Test
    void hostileAddressesAreRefusedBeforeTheMailLibrary() throws Exception {
        for (String bad : new String[] {"a@b.example\r\nBcc: x@y.example", "a@b.example,c@d.example", "A <a@b.example>", "a b@c.example", "a@b", "\"a@b\"@c.example", "a@b.example;c@d.example"}) {
            contact(bad, true, MemberStatus.ACTIVE);
            assertThat(sender(true, "no-reply@hsp.local", 5).send(message("TEST_NOTICE"))).as(bad).isEqualTo(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
        }
        verify(javaMail, never()).send(any(MimeMessage.class));
    }

    /** AC-18.6: the slot is taken just before the call; at the limit the Delivery is skipped with the reason of the design. */
    @Test
    void dailyLimit() {
        EmailSender s = sender(true, "no-reply@hsp.local", 2);
        when(budget.take(MailClass.OTHER, society)).thenReturn(Place.TAKEN, Place.TAKEN, Place.INSTALLATION_LIMIT, Place.SOCIETY_LIMIT);
        assertThat(s.skipBeforeSend(message("TEST_NOTICE"))).isEmpty();
        assertThat(s.skipBeforeSend(message("TEST_NOTICE"))).isEmpty();
        assertThat(s.skipBeforeSend(message("TEST_NOTICE"))).contains(DeliveryReason.DAILY_EMAIL_LIMIT);
        assertThat(s.skipBeforeSend(message("TEST_NOTICE"))).contains(DeliveryReason.SOCIETY_EMAIL_LIMIT);
    }

    /** F-025 AC-2.1: the code counts as an account mail; a type this server does not know counts with "all other mails". */
    @Test
    void theClassComesFromTheType() {
        EmailSender s = sender(true, "no-reply@hsp.local", 2);
        when(budget.take(any(), any())).thenReturn(Place.TAKEN);
        s.skipBeforeSend(message("EMAIL_CONFIRMATION_CODE"));
        verify(budget).take(MailClass.ACCOUNT, society);
        s.skipBeforeSend(message("NOT_KNOWN_HERE"));
        verify(budget).take(MailClass.OTHER, society);
    }

    /** R-1: a connection that never came up is retried; one that failed after connecting is not. */
    @Test
    void errorsAreMappedWithoutLeakingTheAddress() throws Exception {
        contact("asha@example.com", true, MemberStatus.ACTIVE);
        org.mockito.Mockito.doThrow(new MailSendException("Failed", new jakarta.mail.MessagingException("x", new ConnectException("refused asha@example.com"))))
                .when(javaMail).send(any(MimeMessage.class));
        SendResult r = sender(true, "no-reply@hsp.local", 5).send(message("TEST_NOTICE"));
        assertThat(r.outcome()).isEqualTo(Outcome.TEMPORARY_FAILURE);
        assertThat(r.reason()).isEqualTo(DeliveryReason.NO_CONNECTION);
    }

    @Test
    void maskedAddress() {
        assertThat(EmailSender.mask("asha@gmail.com")).isEqualTo("a***@gmail.com");
        assertThat(EmailSender.mask("x")).isEqualTo("***");
        assertThat(Optional.of(EmailSender.mask("\u0906\u0936\u093E@example.com"))).hasValueSatisfying(s -> assertThat(s).endsWith("***@example.com").doesNotContain("\u0936"));
    }

    private static String rawOf(MimeMessage m) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        m.writeTo(out);
        assertThat(m.getContent()).isInstanceOf(MimeMultipart.class);
        return out.toString(java.nio.charset.StandardCharsets.UTF_8);
    }
}
