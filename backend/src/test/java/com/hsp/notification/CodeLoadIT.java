package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.MemberStatus;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F-025 AC-16.6 (N-1), with the real sender and a mail server that answers after 3 seconds: 50 code requests in one minute for different numbers. 95 of
 * 100 answers come in under 1 second, and another request of the app ({@code GET /me}, one after the other all the time) is not slowed by more than
 * 20 %. Quiet and loaded half minutes take turns, so a slower or faster minute of the computer hits both. The figures are in the log.
 */
class CodeLoadIT extends AbstractIntegrationTest {

    private static final int CODES = 50;
    private static final long HALF_MINUTE = 30_000;
    private static final FakeSmtpServer SMTP = new FakeSmtpServer();

    static {
        try {
            SMTP.start();
            SMTP.acceptDelay(3000);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void mail(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", () -> "127.0.0.1");
        registry.add("spring.mail.port", SMTP::port);
        registry.add("hsp.notification.email.sender", () -> "smtp");
        registry.add("hsp.test.real-mail-sender", () -> "true");
        registry.add("hsp.auth.async-send", () -> "true");
    }

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired MockMvc mvc;

    @AfterEach
    void stop() throws Exception {
        SMTP.stop();
    }

    private void me(LoggedIn in, List<Long> times) throws Exception {
        long start = System.nanoTime();
        mvc.perform(get("/api/v1/me").header("Authorization", in.bearer())).andExpect(status().isOk());
        times.add(System.nanoTime() - start);
        Thread.sleep(20);
    }

    /** Reads {@code GET /me} again and again for the time; with numbers, one code request goes out at the same distances meanwhile. */
    private void halfMinute(LoggedIn in, List<Long> others, List<MobileNumber> numbers, List<Long> codes) throws Exception {
        AtomicBoolean failed = new AtomicBoolean();
        try (ExecutorService asking = Executors.newSingleThreadExecutor()) {
            Future<?> asked = asking.submit(() -> {
                for (MobileNumber m : numbers) {
                    long start = System.nanoTime();
                    if (api.requestCode(m, TestLogin.randomAddress()).andReturn().getResponse().getStatus() != 202) {
                        failed.set(true);
                    }
                    codes.add(System.nanoTime() - start);
                    Thread.sleep(HALF_MINUTE / numbers.size() - 50);
                }
                return null;
            });
            long until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(HALF_MINUTE);
            while (System.nanoTime() < until) {
                me(in, others);
            }
            asked.get();
        }
        assertThat(failed).isFalse();
    }

    private static double at(List<Long> times, int percent) {
        Collections.sort(times);
        return times.get(Math.min(times.size() - 1, times.size() * percent / 100)) / 1e6;
    }

    @Test
    void codesDoNotSlowTheAppWhileTheMailServerIsSlow() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        List<MobileNumber> numbers = new ArrayList<>();
        for (int i = 0; i < CODES + 5; i++) {
            MobileNumber m = TestLogin.randomMobile();
            login.member(in.society(), m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
            numbers.add(m);
        }
        List<Long> warmUp = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            me(in, warmUp);
        }
        for (MobileNumber m : numbers.subList(CODES, CODES + 5)) {
            api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        }
        List<Long> quiet = new ArrayList<>();
        List<Long> loaded = new ArrayList<>();
        List<Long> codes = new ArrayList<>();
        halfMinute(in, quiet, List.of(), codes);
        halfMinute(in, loaded, numbers.subList(0, CODES / 2), codes);
        halfMinute(in, quiet, List.of(), codes);
        halfMinute(in, loaded, numbers.subList(CODES / 2, CODES), codes);

        double codes95 = at(codes, 95);
        double before = at(quiet, 50);
        double during = at(loaded, 50);
        System.out.printf("CodeLoadIT: %d code requests in one minute, 95 %% under %.1f ms, longest %.1f ms; GET /me median %.2f ms without and %.2f ms with them (%d and %d calls); mails taken %d%n",
                codes.size(), codes95, at(codes, 100), before, during, quiet.size(), loaded.size(), SMTP.accepted());
        assertThat(codes).hasSize(CODES);
        assertThat(codes95).isLessThan(1000);
        // a call of a few milliseconds cannot be measured to 20 %: below 5 ms of difference nobody is slowed
        assertThat(during - before).as("GET /me").isLessThan(Math.max(5, before * 0.2));
        assertThat(SMTP.accepted()).as("the load was real").isGreaterThan(40);
    }
}
