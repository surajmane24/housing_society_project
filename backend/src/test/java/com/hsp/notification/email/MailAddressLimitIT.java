package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.RecordingSender;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.email.MailBudget.Purpose;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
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
 * society, and at most 10 login codes (US-11: up to four people may share a mailbox). The address is counted by a keyed hash.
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
    @Autowired AuthApi api;
    @Autowired RecordingLoginCodeSender codes;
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

    /**
     * AC-2.5, 4.1 (f): four people of a society share a mailbox. It gets eight login codes in an hour for devices nobody knows (before B-095 all
     * ten); for the ninth the answer is the same, but no mail goes out, the code can never be used, and the society loses no place of its share. The two
     * places that are kept: {@code MailLoginPlacesIT}.
     */
    @Test
    void aSharedMailboxGetsEightLoginCodesAnHourFromUnknownDevices() throws Exception {
        var society = login.society();
        List<Member> people = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Member member = login.member(society, Set.of(Role.OWNER), MemberStatus.ACTIVE);
            owner.update("update person set email = ? where id = ?", i % 2 == 0 ? address : address.toUpperCase(), member.getPersonId());
            people.add(member);
        }
        List<String> answers = new ArrayList<>();
        List<Boolean> armed = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            if (i % 4 == 0) {
                clock.advance(Duration.ofSeconds(61)); // one code a minute per number
            }
            var number = people.get(i % 4).getPerson().getMobile();
            String body = api.requestCode(number, TestLogin.randomAddress()).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
            UUID id = UUID.fromString(JsonPath.read(body, "$.codeRequestId"));
            answers.add(body.replace(id.toString(), "ID").replace(number.masked(), "NUMBER"));
            armed.add(owner.queryForObject("select deliverable and mail_hash is not null from login_code where id = ?", Boolean.class, id));
        }
        assertThat(answers).as("the same answer for every request").containsOnly(answers.get(0));
        assertThat(armed.subList(0, 8)).containsOnly(true);
        assertThat(armed.subList(8, 12)).as("the 9th to the 12th are never armed").containsOnly(false);
        assertThat(codes.mailsTo(address)).hasSize(8);
        assertThat(owner.queryForObject("select sum(sent) from mail_daily_count where mail_class = 'LOGIN' and scope_id = ?", Integer.class, society.getId()))
                .isEqualTo(8);

        // the confirmation codes of the same mailbox are counted apart
        ask(personWith(address)).andExpect(status().isAccepted());

        clock.advance(Duration.ofMinutes(61));
        api.requestCode(people.get(0).getPerson().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        assertThat(codes.mailsTo(address)).as("an hour later").hasSize(9);
    }

    /** AC-2.5, AC-2.7: two servers at the same moment ask for the login places of one mailbox: ten are taken, by both together. */
    @Test
    void twoServersTakeTheLoginPlacesOfAMailboxOnce() throws Exception {
        MailBudgetStore slow = spy(store);
        doAnswer(call -> {
            Thread.sleep(40);
            return call.callRealMethod();
        }).when(slow).addAddressAttempt(any(), any(), any(), anyBoolean());
        List<MailBudget> servers = List.of(new MailBudget(slow, new NotificationEmailProperties(true, "", null), locks, clock, transactions),
                new MailBudget(slow, new NotificationEmailProperties(true, "", null), locks, clock, transactions));
        String hash = UUID.randomUUID().toString().replace("-", "").repeat(2);
        UUID society = UUID.randomUUID();
        CountDownLatch go = new CountDownLatch(1);
        List<MailBudget.LoginPlace> places = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(6)) {
            List<Future<MailBudget.LoginPlace>> calls = new ArrayList<>();
            for (int i = 0; i < 24; i++) {
                MailBudget server = servers.get(i % 2);
                calls.add(threads.submit(() -> {
                    go.await();
                    return server.takeForLoginCode(hash, society, true);
                }));
            }
            go.countDown();
            for (Future<MailBudget.LoginPlace> call : calls) {
                places.add(call.get());
            }
        }
        assertThat(places.stream().filter(MailBudget.LoginPlace.TAKEN::equals)).hasSize(10);
        assertThat(places.stream().filter(MailBudget.LoginPlace.ADDRESS_LIMIT::equals)).hasSize(14);
    }

    /** AC-2.5, AC-2.7: two servers at the same moment take 3 (proof) and 8 (login; two of the ten are kept for known requests, B-095) places; the two purposes do not share. */
    @Test
    void twoServersTakeEachPlaceOnceAndThePurposesAreApart() throws Exception {
        // a pause between "count" and "insert": without the lock of the address every thread would count before anybody has written
        MailBudgetStore slow = spy(store);
        doAnswer(call -> {
            Thread.sleep(40);
            return call.callRealMethod();
        }).when(slow).addAddressAttempt(any(), any(), any(), anyBoolean());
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
            assertThat(answers.stream().filter(Optional::isEmpty)).as(purpose + " places").hasSize(purpose == Purpose.LOGIN ? 8 : 3);
            assertThat(answers.stream().flatMap(Optional::stream)).as("the next try is within the hour")
                    .allSatisfy(t -> assertThat(t).isBetween(clock.instant().plus(Duration.ofMinutes(58)), clock.instant().plus(Duration.ofMinutes(60))));
        }
    }
}
