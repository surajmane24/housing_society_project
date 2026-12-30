package com.hsp.notification.email;

import com.hsp.auth.service.LoginCodeMail;
import com.hsp.auth.service.LoginCodeSender;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.email.EmailComposer.Composed;
import com.hsp.notification.template.TemplateCatalogue;
import com.hsp.notification.template.TemplateRenderer;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * The login code as an e-mail (F-025 D-1, US-3; ADR-016 amendment 2026-12-27), in the language of the person when its texts are approved. It is
 * not a Notification: no preference, quiet hours or society switch holds it back, and it leaves no request, Delivery, Inbox item or copy
 * (AC-3.9, 14.3, 14.7). The mail names the society, and the person only at an address he confirmed (B-097), and has no link and no number (AC-3.2). Nothing is logged here.
 */
@Component
@ConditionalOnProperty(name = "hsp.auth.code-delivery", havingValue = "email")
@ConditionalOnProperty(name = "hsp.notification.email.sender", havingValue = "smtp")
public class EmailLoginCodeSender implements LoginCodeSender {

    private final SmtpMail smtp;
    private final TemplateRenderer texts;

    public EmailLoginCodeSender(SmtpMail smtp, TemplateRenderer texts) {
        this.smtp = smtp;
        this.texts = texts;
    }

    @Override
    public Result send(LoginCodeMail mail) {
        SendResult result = smtp.send(mail.toAddress(), compose(mail)).result();
        return switch (result.outcome()) {
            case ACCEPTED -> Result.OK;
            case TEMPORARY_FAILURE -> new Result(Outcome.TEMPORARY, result.reason().name());
            case PERMANENT_FAILURE -> new Result(Outcome.FAILED, result.reason().name());
        };
    }

    Composed compose(LoginCodeMail mail) {
        Map<String, String> values = new HashMap<>(Map.of("code", mail.code(), "minutes", Long.toString(mail.validFor().toMinutes()), "society", mail.societyName()));
        String body = "logincode.body";
        if (mail.personName() == null) {
            body += TemplateCatalogue.UNNAMED;
        } else {
            values.put("name", mail.personName());
        }
        // one language for the whole mail: English while one of its texts is a draft
        String language = texts.languageOfTexts(mail.language(), "logincode.subject", body, "logincode.reason");
        return EmailComposer.compose(mail.societyName(), texts.plainText("logincode.subject", language, values), texts.plainText(body, language, values),
                texts.plainText("logincode.reason", language, values), "", "");
    }
}
