package com.hsp.notification.email;

import com.hsp.common.contact.EmailAddress;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.store.EmailStore;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.society.service.SocietyService;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The e-mail {@link ChannelSender} (US-5, design 5.6): one e-mail to the one address of the Recipient, as plain text and simple HTML in
 * his language, from "<Society name> via HSP" at the server's no-reply address, with a footer. The address is looked up here and
 * only here (never in a Delivery, attempt or log, AC-8.7, AC-18.3). It is the address of a <b>confirmed</b> person (Q3, BR-9); only the
 * confirmation code goes to an address not yet confirmed (AC-6.5). Set up only when switched on, with a mail server and a From
 * address (AC-19.2). The daily limits are counted just before the call ({@link MailBudget}), the mail itself goes out through {@link SmtpMail}. Provider answers are mapped by {@link EmailErrors}: a
 * send that may have been delivered is never retried.
 */
@Component
@ConditionalOnProperty(name = "hsp.notification.email.sender", havingValue = "smtp")
public class EmailSender implements ChannelSender {

    private static final Logger log = LoggerFactory.getLogger(EmailSender.class);

    private final SmtpMail smtp;
    private final NotificationContacts contacts;
    private final SocietyService societies;
    private final TemplateCatalogue templates;
    private final NotificationCatalogue catalogue;
    private final EmailStore store;
    private final MailBudget budget;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;
    private final String webAppUrl;

    public EmailSender(SmtpMail smtp, NotificationContacts contacts, SocietyService societies, TemplateCatalogue templates,
            NotificationCatalogue catalogue, EmailStore store, MailBudget budget, PlatformTransactionManager transactions,
            @Value("${hsp.web-app-url:}") String webAppUrl) {
        this.smtp = smtp;
        this.contacts = contacts;
        this.societies = societies;
        this.templates = templates;
        this.catalogue = catalogue;
        this.store = store;
        this.budget = budget;
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactions);
        this.webAppUrl = webAppUrl == null ? "" : webAppUrl.strip().replaceAll("/+$", "");
    }

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    @Override
    public boolean isSetUp() {
        return smtp.offReason().isEmpty();
    }

    @Override
    public String statusText() {
        return smtp.offReason().map(r -> "off: " + r).orElse("on");
    }

    /** AC-18.6, F-025 US-2: one place of the day is taken here, in the class of the type; at a limit the Delivery is skipped. */
    @Override
    public Optional<DeliveryReason> skipBeforeSend(OutgoingMessage message) {
        if (message.attempt() > 1) {
            return Optional.empty(); // B-114: its place was taken at the first try, also when that was yesterday
        }
        NotificationTypeDefinition type = catalogue.isType(message.type()) ? catalogue.type(message.type()) : null;
        if (type != null && type.placeTakenByRequest()) {
            return Optional.empty(); // B-091: a second place would be lost, or refuse a mail whose place is taken
        }
        MailClass mailClass = type == null ? MailClass.OTHER : type.mailClass();
        return switch (budget.take(mailClass, message.societyId())) {
            case TAKEN -> Optional.empty();
            case INSTALLATION_LIMIT -> Optional.of(DeliveryReason.DAILY_EMAIL_LIMIT);
            case SOCIETY_LIMIT -> Optional.of(DeliveryReason.SOCIETY_EMAIL_LIMIT);
        };
    }

    @Override
    public SendResult send(OutgoingMessage message) {
        try {
            if (smtp.offReason().isPresent()) {
                return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
            }
            Prepared prepared = readTx.execute(s -> prepare(message));
            if (prepared == null || prepared.refusal != null) {
                return SendResult.permanent(prepared == null ? DeliveryReason.NO_CONFIRMED_EMAIL : prepared.refusal);
            }
            // the masked address is kept for the log before the call, so a failed call still shows where it was going (AC-13.2)
            String masked = EmailAddress.mask(prepared.address);
            try {
                writeTx.executeWithoutResult(s -> store.setAddressMasked(message.deliveryId(), masked));
            } catch (RuntimeException e) {
                log.warn("Delivery {}: the masked address could not be saved ({})", message.deliveryId(), e.getClass().getSimpleName());
            }
            SmtpMail.Sent sent = smtp.send(prepared.address, prepared.composed);
            if (sent.error() != null) {
                logNotSent(message, sent.error(), sent.result());
            }
            return sent.result();
        } catch (Exception e) {
            // only the kind of error is logged: the text of a mail exception can hold the address (AC-18.3)
            SendResult result = EmailErrors.map(e);
            logNotSent(message, e.getClass().getSimpleName(), result);
            return result;
        }
    }

    private static void logNotSent(OutgoingMessage message, String error, SendResult result) {
        log.warn("Delivery {}: e-mail not sent ({} -> {} {})", message.deliveryId(), error, result.outcome(), result.reason());
    }

    private record Prepared(String address, EmailComposer.Composed composed, DeliveryReason refusal) {}

    private Prepared prepare(OutgoingMessage message) {
        ContactFacts facts = contacts.contacts(List.of(message.memberId())).get(message.memberId());
        NotificationTypeDefinition type = catalogue.isType(message.type()) ? catalogue.type(message.type()) : null;
        boolean fromRequest = type != null && type.addressFromRequest();
        // facts are missing when the person was removed while his message waited for the next day (B-091): it still goes to the mailbox he had
        if (facts == null ? !fromRequest || message.addressOverride() == null : !facts.isActive() && (type == null || !type.anyStatus())) {
            return new Prepared(null, null, DeliveryReason.NO_CONFIRMED_EMAIL);
        }
        String address;
        boolean mayUse;
        if (fromRequest || message.addressOverride() != null) {
            // F-025 design 5.7: this address is in memory only. Without it (a Delivery the worker found) nothing goes to the address of the person instead
            address = message.addressOverride() == null ? "" : message.addressOverride().value();
            mayUse = fromRequest;
        } else {
            address = facts.email() == null ? "" : facts.email().strip();
            mayUse = facts.emailConfirmed() || type != null && type.unconfirmedEmailAllowed();
        }
        if (!mayUse || address.isEmpty()) {
            return new Prepared(null, null, DeliveryReason.NO_CONFIRMED_EMAIL);
        }
        // an address from before the format rule (E-14); SmtpMail checks it again
        if (EmailAddress.parse(address).isEmpty()) {
            return new Prepared(null, null, DeliveryReason.ADDRESS_REFUSED);
        }
        String language = templates.languageOfType(message.type(), facts == null ? "en" : facts.language());
        String society = societies.nameOf(message.societyId());
        String url = webAppUrl.isEmpty() ? "" : webAppUrl + "/profile";
        String reason = fill(templates.text("email.footer.reason", language), society, url);
        String settings = url.isEmpty() ? "" : fill(templates.text("email.footer.settings", language), society, url);
        return new Prepared(address, EmailComposer.compose(society, message.title(), message.body(), reason, settings, url), null);
    }

    private static String fill(String template, String society, String url) {
        return template == null ? "" : template.replace("{society}", society == null ? "" : society).replace("{url}", url);
    }
}
