package com.hsp.auth.service;

import com.hsp.common.contact.MobileNumber;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Local development only (Q1, AC-8.5): the code goes as a mail to {@code <number>@otp.hsp.local} on the local mail
 * catcher (Mailpit, http://localhost:8025), so a tester can log in without an SMS. Active only when
 * {@code hsp.auth.code-delivery=mail-catcher}, which the start-up guard refuses outside local, test and dev.
 */
@Component
@ConditionalOnProperty(name = "hsp.auth.code-delivery", havingValue = "mail-catcher")
public class MailCatcherLoginCodeSender implements LoginCodeSender {

    /** Text of the requirements, section 7. English only in F-002. */
    static final String TEXT = "%s is your HSP login code. Valid for 5 minutes. Do not share it with anyone.";

    private final JavaMailSender mail;

    public MailCatcherLoginCodeSender(JavaMailSender mail) {
        this.mail = mail;
    }

    @Override
    public void send(MobileNumber mobile, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom("login@hsp.local");
        message.setTo(mobile.e164().substring(1) + "@otp.hsp.local");
        message.setSubject("HSP login code");
        message.setText(TEXT.formatted(code));
        mail.send(message);
    }

    @Override
    public boolean deliversToRealPhones() {
        return false;
    }
}
