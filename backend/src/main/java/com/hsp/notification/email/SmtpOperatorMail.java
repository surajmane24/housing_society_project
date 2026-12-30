package com.hsp.notification.email;

import com.hsp.common.ops.OperatorMail;
import com.hsp.notification.api.ChannelSender.Outcome;
import com.hsp.notification.api.MailClass;
import org.springframework.stereotype.Component;

/** A warning to the operator over SMTP (B-073), from the mail class of its own. English only; nothing is stored. */
@Component
class SmtpOperatorMail implements OperatorMail {

    private static final String REASON = "You get this mail because your address is set as the operator address of this HSP server (HSP_OPERATOR_EMAIL).";

    private final SmtpMail smtp;
    private final MailBudget budget;

    SmtpOperatorMail(SmtpMail smtp, MailBudget budget) {
        this.smtp = smtp;
        this.budget = budget;
    }

    @Override
    public boolean takePlace() {
        return budget.take(MailClass.OPERATOR, MailBudgetStore.INSTALLATION) == MailBudget.Place.TAKEN;
    }

    @Override
    public Result send(String to, String subject, String text) {
        Outcome outcome = smtp.send(to, EmailComposer.compose("HSP", subject, text, REASON, "", "")).result().outcome();
        return switch (outcome) {
            case ACCEPTED -> Result.ACCEPTED;
            case TEMPORARY_FAILURE -> Result.TRY_AGAIN;
            case PERMANENT_FAILURE -> Result.NOT_SENT;
        };
    }
}
