package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.RecordingSender;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.email.MailBudget.Purpose;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * F-025 AC-2.5 (B-045, F-010 SEC-6): at most 3 codes that prove a mailbox go to one address in 60 minutes, whoever asks, in whatever
 * society; the address is counted by a keyed hash. The login codes (10 an hour) come with slice B; their counter is tested here alone.
 */
class MailAddressLimitIT extends AbstractIntegrationTest {

    private static final Pattern CODE = Pattern.compile("\\b([0-9]{6})\\b");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    @Autowired MailBudgetStore store;
    @Autowired AdvisoryLock locks;
    @Autowired PlatformTransactionManager transactions;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();
    final String address = "victim." + UUID.randomUUID().toString().substring(0, 8) + "@example.in";

    @BeforeEach
    @AfterEach
    void clean() {
        email.reset();
        clock.reset();
    }

    private LoggedIn personWith(String address) {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        owner.update("update person set email = ?, email_confirmed_at = null where id = ?", address, in.person().getId());
        return in;
    }

    private ResultActions ask(LoggedIn in) throws Exception {
        return mvc.perform(post("/api/v1/me/email-confirmation").header("Authorization", in.bearer()));
    }

    private int codesOf(LoggedIn in) {
        return owner.queryForObject("select count(*) from email_confirmation where member_id = ?", Integer.class, in.member().getId());
    }

    /** Four people of four societies type the same address: the mailbox gets three codes, the fourth person is told when to try again. */
    @Test
    void aMailboxGetsThreeCodesAnHourWhoeverAsks() throws Exception {
        ask(personWith(address)).andExpect(status().isAccepted());
        ask(personWith(address.toUpperCase())).andExpect(status().isAccepted());
        ask(personWith("  " + address + " ")).andExpect(status().isAccepted());
        LoggedIn fourth = personWith(address);
        ask(fourth).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.retryAt").exists())
                .andExpect(jsonPath("$.retryAfterSeconds").isNumber()).andExpect(header().exists("Retry-After"));
        assertThat(email.calls()).as("mails to the address").hasSize(3);
        assertThat(codesOf(fourth)).as("a refused request leaves no code").isZero();

        // another mailbox is not touched
        ask(personWith("other." + address)).andExpect(status().isAccepted());

        clock.advance(Duration.ofMinutes(61));
        LoggedIn later = personWith(address);
        ask(later).andExpect(status().isAccepted());
    }

    /** The limit of the mailbox refuses a new code; the code this person already holds stays good. */
    @Test
    void aRefusedRequestDoesNotSpoilTheOpenCode() throws Exception {
        LoggedIn first = personWith(address);
        ask(first).andExpect(status().isAccepted());
        Matcher code = CODE.matcher(email.calls().get(0).body());
        assertThat(code.find()).isTrue();
        ask(personWith(address)).andExpect(status().isAccepted());
        ask(personWith(address)).andExpect(status().isAccepted());
        ask(first).andExpect(status().isTooManyRequests());
        mvc.perform(post("/api/v1/me/email-confirmation/verify").header("Authorization", first.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code.group(1) + "\"}")).andExpect(status().isOk());
    }

    /** A request that is refused for another reason takes no place of the mailbox. */
    @Test
    void theOwnLimitOfAPersonIsAskedFirst() throws Exception {
        LoggedIn in = personWith(address);
        for (int i = 0; i < 3; i++) {
            ask(in).andExpect(status().isAccepted());
        }
        owner.update("update person set email = ? where id = ?", "second." + address, in.person().getId());
        int before = owner.queryForObject("select count(*) from mail_address_attempt", Integer.class);
        ask(in).andExpect(status().isTooManyRequests());
        assertThat(owner.queryForObject("select count(*) from mail_address_attempt", Integer.class)).isEqualTo(before);
    }

    /** AC-2.5, AC-14.1: the table holds a keyed hash of 64 hex digits, never the address and not a plain hash of it. */
    @Test
    void theAddressIsNeverStoredReadable() throws Exception {
        Instant start = clock.instant();
        ask(personWith(address)).andExpect(status().isAccepted());
        List<String> rows = owner.queryForList("select a::text from mail_address_attempt a where created_at >= ?", String.class, java.sql.Timestamp.from(start));
        String plain = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(("email:" + address).getBytes()));
        assertThat(rows).isNotEmpty().allSatisfy(r -> assertThat(r).matches(".*[0-9a-f]{64}.*").doesNotContain("@", "victim", plain));
    }

    /** AC-2.5, AC-2.7: two servers at the same moment take 3 (proof) and 10 (login) places; the two purposes do not share. */
    @Test
    void twoServersTakeEachPlaceOnceAndThePurposesAreApart() throws Exception {
        // a pause between "count" and "insert": without the lock of the address every thread would count before anybody has written
        MailBudgetStore slow = spy(store);
        doAnswer(call -> {
            Thread.sleep(40);
            return call.callRealMethod();
        }).when(slow).addAddressAttempt(any(), any(), any());
        MailBudget first = new MailBudget(slow, new NotificationEmailProperties(true, "", null), locks, clock, transactions);
        MailBudget second = new MailBudget(slow, new NotificationEmailProperties(true, "", null), locks, clock, transactions);
        String hash = UUID.randomUUID().toString().replace("-", "").repeat(2);
        for (Purpose purpose : Purpose.values()) {
            CountDownLatch go = new CountDownLatch(1);
            List<Optional<Instant>> answers = new ArrayList<>();
            try (ExecutorService threads = Executors.newFixedThreadPool(6)) {
                List<Future<Optional<Instant>>> calls = new ArrayList<>();
                for (int i = 0; i < 24; i++) {
                    MailBudget server = i % 2 == 0 ? first : second;
                    calls.add(threads.submit(() -> {
                        go.await();
                        return server.takeForAddress(purpose, hash);
                    }));
                }
                go.countDown();
                for (Future<Optional<Instant>> call : calls) {
                    answers.add(call.get());
                }
            }
            assertThat(answers.stream().filter(Optional::isEmpty)).as(purpose + " places").hasSize(purpose == Purpose.LOGIN ? 10 : 3);
            assertThat(answers.stream().flatMap(Optional::stream)).as("the next try is within the hour")
                    .allSatisfy(t -> assertThat(t).isBetween(clock.instant().plus(Duration.ofMinutes(58)), clock.instant().plus(Duration.ofMinutes(60))));
        }
    }
}
