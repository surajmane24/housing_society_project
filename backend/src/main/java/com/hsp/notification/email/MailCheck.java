package com.hsp.notification.email;

import com.hsp.common.contact.EmailAddress;
import com.hsp.notification.api.ChannelSender.Outcome;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.template.TemplateRenderer;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * The operator command {@code mail-check} (F-025 AC-10.5): one fixed mail without a code, a name or a link, to see whether this server hands mail
 * to the mail server. Accepted does not mean that it arrives (OC-1). It takes a place of the class "Other account mails". Nothing is stored or logged.
 */
@Component
public class MailCheck {

    /** @param problem the kind of error for the operator, without an address or a secret; null when the mail was accepted */
    public record Result(boolean accepted, String problem) {}

    private final SmtpMail smtp;
    private final MailBudget budget;
    private final TemplateRenderer texts;

    public MailCheck(SmtpMail smtp, MailBudget budget, TemplateRenderer texts) {
        this.smtp = smtp;
        this.budget = budget;
        this.texts = texts;
    }

    /** Call it outside a transaction. */
    public Result send(EmailAddress to) {
        var off = smtp.offReason();
        if (off.isPresent()) {
            return new Result(false, "e-mail is off on this server: " + off.get());
        }
        // the class has no share per society, so there is no society
        if (budget.take(MailClass.ACCOUNT, MailBudgetStore.INSTALLATION) != MailBudget.Place.TAKEN) {
            return new Result(false, "the daily limit of account mails is reached");
        }
        SmtpMail.Sent sent = smtp.send(to.value(), EmailComposer.compose("HSP", text("mailcheck.subject"), text("mailcheck.body"), text("mailcheck.reason"), "", ""));
        if (sent.result().outcome() == Outcome.ACCEPTED) {
            return new Result(true, null);
        }
        return new Result(false, sent.result().reason().name() + (sent.error() == null ? "" : ", " + sent.error()));
    }

    private String text(String key) {
        return texts.plainText(key, "en", Map.of());
    }
}
