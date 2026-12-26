package com.hsp.notification.email;

import com.hsp.common.contact.EmailAddress;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.email.EmailComposer.Composed;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * The one way a mail leaves the server (F-025 design 5.4, taken out of {@link EmailSender}): one composed mail to one address over SMTP, as plain
 * text and HTML, from the server's no-reply address, without Reply-To, Cc or Bcc. It makes one try, takes no place in a limit, keeps no copy and
 * logs nothing; the caller logs the kind of error only, because the text of a mail exception can hold the address (AC-14.5, F-010 AC-18.3).
 */
@Component
public class SmtpMail {

    /** @param error the simple class name of the exception, for the log; null when there was none */
    record Sent(SendResult result, String error) {}

    private final ObjectProvider<JavaMailSender> mail;
    private final NotificationEmailProperties properties;
    private final Environment environment;

    public SmtpMail(ObjectProvider<JavaMailSender> mail, NotificationEmailProperties properties, Environment environment) {
        this.mail = mail;
        this.properties = properties;
        this.environment = environment;
    }

    /** Why e-mail is off on this server, or empty when it is on (F-010 AC-19.2). Never a secret. */
    Optional<String> offReason() {
        if (!properties.enabled()) {
            return Optional.of("switched off");
        }
        String host = environment.getProperty("spring.mail.host");
        if (host == null || host.isBlank() || mail.getIfAvailable() == null) {
            return Optional.of("no mail host");
        }
        if (EmailAddress.parse(properties.fromAddress()).isEmpty()) {
            return Optional.of("no valid From address");
        }
        return Optional.empty();
    }

    /** Sends it now. Never throws. The format of the address is checked before the mail library sees it (header injection, E-14). */
    Sent send(String to, Composed composed) {
        Optional<EmailAddress> address = EmailAddress.parse(to);
        if (address.isEmpty()) {
            return new Sent(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED), null);
        }
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null || offReason().isPresent()) {
            return new Sent(SendResult.permanent(DeliveryReason.PROVIDER_ERROR), null);
        }
        try {
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
            helper.setFrom(new InternetAddress(properties.fromAddress(), composed.fromName(), "UTF-8"));
            helper.setTo(new InternetAddress(address.get().value(), null, "UTF-8"));
            helper.setSubject(composed.subject());
            helper.setText(composed.text(), composed.html());
            sender.send(mime);
            return new Sent(SendResult.accepted(), null);
        } catch (Exception e) {
            return new Sent(EmailErrors.map(e), e.getClass().getSimpleName());
        }
    }
}
