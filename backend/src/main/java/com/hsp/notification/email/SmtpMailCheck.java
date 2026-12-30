package com.hsp.notification.email;

import com.hsp.common.contact.EmailAddress;
import com.hsp.notification.api.ChannelSender.Outcome;
import com.hsp.notification.api.MailCheck;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.template.TemplateRenderer;
import java.util.Map;
import org.springframework.stereotype.Component;

/** The mail of {@code mail-check} over SMTP. It takes a place of the class "Other account mails"; nothing is stored or logged. */
@Component
class SmtpMailCheck implements MailCheck {

    private final SmtpMail smtp;
    private final MailBudget budget;
    private final TemplateRenderer texts;

    SmtpMailCheck(SmtpMail smtp, MailBudget budget, TemplateRenderer texts) {
        this.smtp = smtp;
        this.budget = budget;
        this.texts = texts;
    }

    @Override
    public Result send(EmailAddress to) {
        var off = smtp.offReason();
        if (off.isPresent()) {
            return new Result(false, "e-mail is off on this server: " + off.get());
        }
        // a command of the operator belongs to no society, so it takes no share of one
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
