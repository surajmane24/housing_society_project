package com.hsp.notification.email;

import com.hsp.common.time.BusinessTime;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.store.EmailStore;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.society.service.SocietyService;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The e-mail {@link ChannelSender} (US-5, design 5.6): one e-mail to the one address of the Recipient, as plain text and simple HTML in
 * his language, from "<Society name> via HSP" at the server's no-reply address, with a footer. The address is looked up here and
 * only here (never in a Delivery, attempt or log, AC-8.7, AC-18.3). It is the address of a <b>confirmed</b> person (Q3, BR-9); only the
 * confirmation code goes to an address not yet confirmed (AC-6.5). Set up only when switched on, with a mail server and a From
 * address (AC-19.2). The daily limit is counted just before the call (AC-18.6). Provider answers are mapped by {@link EmailErrors}: a
 * send that may have been delivered is never retried.
 */
@Component
@ConditionalOnProperty(name = "hsp.notification.email.sender", havingValue = "smtp")
public class EmailSender implements ChannelSender {

    private static final Logger log = LoggerFactory.getLogger(EmailSender.class);
    /** One address, no control character, no list or group syntax (header injection): checked before the mail library sees it. */
    private static final Pattern ADDRESS = Pattern.compile("^[^\\s@<>()\\[\\],;:\\\\\"\\p{Cntrl}]{1,64}@[^\\s@<>()\\[\\],;:\\\\\"\\p{Cntrl}]{1,190}\\.[^\\s@<>()\\[\\],;:\\\\\"\\p{Cntrl}]{2,}$");

    private final ObjectProvider<JavaMailSender> mail;
    private final NotificationEmailProperties properties;
    private final NotificationContacts contacts;
    private final SocietyService societies;
    private final TemplateCatalogue templates;
    private final NotificationCatalogue catalogue;
    private final EmailStore store;
    private final Environment environment;
    private final Clock clock;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;
    private final String webAppUrl;
    private final AtomicReference<LocalDate> warnedOn = new AtomicReference<>();

    public EmailSender(ObjectProvider<JavaMailSender> mail, NotificationEmailProperties properties, NotificationContacts contacts,
            SocietyService societies, TemplateCatalogue templates, NotificationCatalogue catalogue, EmailStore store, Environment environment,
            Clock clock, PlatformTransactionManager transactions, @Value("${hsp.web-app-url:}") String webAppUrl) {
        this.mail = mail;
        this.properties = properties;
        this.contacts = contacts;
        this.societies = societies;
        this.templates = templates;
        this.catalogue = catalogue;
        this.store = store;
        this.environment = environment;
        this.clock = clock;
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactions);
        this.webAppUrl = webAppUrl == null ? "" : webAppUrl.strip().replaceAll("/+$", "");
    }

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    /** Why e-mail is off on this server, or empty when it is on (AC-19.2). Never a secret. */
    Optional<String> offReason() {
        if (!properties.enabled()) {
            return Optional.of("switched off");
        }
        String host = environment.getProperty("spring.mail.host");
        if (host == null || host.isBlank() || mail.getIfAvailable() == null) {
            return Optional.of("no mail host");
        }
        if (!validFrom(properties.fromAddress())) {
            return Optional.of("no valid From address");
        }
        return Optional.empty();
    }

    @Override
    public boolean isSetUp() {
        return offReason().isEmpty();
    }

    @Override
    public String statusText() {
        return offReason().map(r -> "off: " + r).orElse("on");
    }

    /** AC-18.6: the day's count is taken here, atomically; at the limit the Delivery is skipped and one line a day is logged. */
    @Override
    public Optional<DeliveryReason> skipBeforeSend(OutgoingMessage message) {
        LocalDate today = BusinessTime.today(clock);
        if (store.takeDailySlot(today, properties.limits().otherPerDay())) {
            return Optional.empty();
        }
        if (!today.equals(warnedOn.getAndSet(today))) {
            log.warn("The daily e-mail limit of {} is reached: further e-mails of today are skipped", properties.limits().otherPerDay());
        }
        return Optional.of(DeliveryReason.DAILY_EMAIL_LIMIT);
    }

    @Override
    public SendResult send(OutgoingMessage message) {
        try {
            JavaMailSender sender = mail.getIfAvailable();
            if (sender == null || offReason().isPresent()) {
                return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
            }
            Prepared prepared = readTx.execute(s -> prepare(message));
            if (prepared == null || prepared.refusal != null) {
                return SendResult.permanent(prepared == null ? DeliveryReason.NO_CONFIRMED_EMAIL : prepared.refusal);
            }
            // the masked address is kept for the log before the call, so a failed call still shows where it was going (AC-13.2)
            String masked = mask(prepared.address);
            try {
                writeTx.executeWithoutResult(s -> store.setAddressMasked(message.deliveryId(), masked));
            } catch (RuntimeException e) {
                log.warn("Delivery {}: the masked address could not be saved ({})", message.deliveryId(), e.getClass().getSimpleName());
            }
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
            EmailComposer.Composed composed = prepared.composed;
            helper.setFrom(new InternetAddress(properties.fromAddress(), composed.fromName(), "UTF-8"));
            helper.setTo(new InternetAddress(prepared.address, null, "UTF-8"));
            helper.setSubject(composed.subject());
            helper.setText(composed.text(), composed.html());
            sender.send(mime);
            return SendResult.accepted();
        } catch (Exception e) {
            // only the kind of error is logged: the text of a mail exception can hold the address (AC-18.3)
            SendResult result = EmailErrors.map(e);
            log.warn("Delivery {}: e-mail not sent ({} -> {} {})", message.deliveryId(), e.getClass().getSimpleName(), result.outcome(), result.reason());
            return result;
        }
    }

    private record Prepared(String address, EmailComposer.Composed composed, DeliveryReason refusal) {}

    private Prepared prepare(OutgoingMessage message) {
        ContactFacts facts = contacts.contacts(List.of(message.memberId())).get(message.memberId());
        if (facts == null || !facts.isActive()) {
            return new Prepared(null, null, DeliveryReason.NO_CONFIRMED_EMAIL);
        }
        boolean mayUse = facts.emailConfirmed() || catalogue.isType(message.type()) && catalogue.type(message.type()).unconfirmedEmailAllowed();
        String address = facts.email() == null ? "" : facts.email().strip();
        if (!mayUse || address.isEmpty()) {
            return new Prepared(null, null, DeliveryReason.NO_CONFIRMED_EMAIL);
        }
        if (!ADDRESS.matcher(address).matches() || address.length() > 254) {
            return new Prepared(null, null, DeliveryReason.ADDRESS_REFUSED);
        }
        String language = templates.language(facts.language());
        String society = societies.nameOf(message.societyId());
        String url = webAppUrl.isEmpty() ? "" : webAppUrl + "/profile";
        String reason = fill(templates.text("email.footer.reason", language), society, url);
        String settings = url.isEmpty() ? "" : fill(templates.text("email.footer.settings", language), society, url);
        return new Prepared(address, EmailComposer.compose(society, message.title(), message.body(), reason, settings, url), null);
    }

    private static String fill(String template, String society, String url) {
        return template == null ? "" : template.replace("{society}", society == null ? "" : society).replace("{url}", url);
    }

    private static boolean validFrom(String address) {
        return address != null && ADDRESS.matcher(address).matches();
    }

    /** {@code a***@gmail.com}: the first character and the domain (AC-13.2, design 3.2). */
    static String mask(String address) {
        int at = address.lastIndexOf('@');
        if (at < 1) {
            return "***";
        }
        return address.substring(0, address.offsetByCodePoints(0, 1)) + "***" + address.substring(at);
    }
}
