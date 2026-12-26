package com.hsp.common.testsupport;

import com.hsp.auth.service.LoginCodeMail;
import com.hsp.auth.service.LoginCodeSender;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Test classpath only. Stands in for the e-mail sender: it keeps the code mails in memory by address, so a test can read the code a mailbox
 * "received" (F-025 design 10.2). The look-up of the person, the mail limits and the arming before it are the real ones. Switched off with
 * {@code hsp.test.real-mail-sender=true} (tests with a real Mailpit).
 */
@Component
@Primary
@ConditionalOnProperty(name = "hsp.test.real-mail-sender", havingValue = "false", matchIfMissing = true)
public class RecordingLoginCodeSender implements LoginCodeSender {

    private final Map<String, List<LoginCodeMail>> sent = new ConcurrentHashMap<>();
    private final AtomicReference<RuntimeException> failure = new AtomicReference<>();
    private volatile long delayMillis;

    @Override
    public Result send(LoginCodeMail mail) {
        if (delayMillis > 0) {
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        RuntimeException toThrow = failure.get();
        if (toThrow != null) {
            throw toThrow;
        }
        sent.computeIfAbsent(EmailAddress.normalise(mail.toAddress()), k -> new CopyOnWriteArrayList<>()).add(mail);
        return Result.OK;
    }

    @Override
    public boolean deliversToRealPhones() {
        return true;
    }

    /** Every code mail to this address, the oldest first. */
    public List<LoginCodeMail> mailsTo(String address) {
        return List.copyOf(sent.getOrDefault(EmailAddress.normalise(address), List.of()));
    }

    public Optional<String> lastCodeTo(String address) {
        List<LoginCodeMail> mails = mailsTo(address);
        return mails.isEmpty() ? Optional.empty() : Optional.of(mails.get(mails.size() - 1).code());
    }

    /** The last code to the address the test data gives the person with this number ({@link TestPeople#emailOf}). */
    public Optional<String> lastCode(MobileNumber mobile) {
        return lastCodeTo(TestPeople.emailOf(mobile));
    }

    public int count(MobileNumber mobile) {
        return mailsTo(TestPeople.emailOf(mobile)).size();
    }

    /** Makes every send fail (E-1) until {@link #reset()}. */
    public void failWith(RuntimeException e) {
        failure.set(e);
    }

    public void delay(long millis) {
        delayMillis = millis;
    }

    public void reset() {
        failure.set(null);
        delayMillis = 0;
    }
}
