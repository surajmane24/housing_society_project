package com.hsp.common.testsupport;

import com.hsp.auth.service.LoginCodeSender;
import com.hsp.common.contact.MobileNumber;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Test classpath only. Stands in for a sender that reaches real phones (AC-8.3): it keeps the codes in memory, so a test
 * can read the code it "received". Switched off with {@code hsp.test.real-mail-sender=true} (the mail catcher test).
 */
@Component
@Primary
@ConditionalOnProperty(name = "hsp.test.real-mail-sender", havingValue = "false", matchIfMissing = true)
public class RecordingLoginCodeSender implements LoginCodeSender {

    private final Map<String, List<String>> sent = new ConcurrentHashMap<>();
    private final AtomicReference<RuntimeException> failure = new AtomicReference<>();
    private volatile long delayMillis;

    @Override
    public void send(MobileNumber mobile, String code) {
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
        sent.computeIfAbsent(mobile.e164(), k -> new ArrayList<>()).add(code);
    }

    @Override
    public boolean deliversToRealPhones() {
        return true;
    }

    public Optional<String> lastCode(MobileNumber mobile) {
        List<String> codes = sent.get(mobile.e164());
        return codes == null || codes.isEmpty() ? Optional.empty() : Optional.of(codes.get(codes.size() - 1));
    }

    public int count(MobileNumber mobile) {
        List<String> codes = sent.get(mobile.e164());
        return codes == null ? 0 : codes.size();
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
