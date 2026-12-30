package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.AuthApi.Device;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.email.MailBudget.LoginPlace;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** B-095 (AC-B095.1 to .3, D-16): of the ten login codes an hour of one mailbox two are kept for known devices; the total stays ten (F-025 AC-12.4). */
class MailLoginPlacesIT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    @Autowired MailBudget budget;
    @Autowired MailBudgetStore store;
    @Autowired AdvisoryLock locks;
    @Autowired PlatformTransactionManager transactions;
    final JdbcTemplate owner = OwnerJdbc.template();
    final String mailbox = "shared." + UUID.randomUUID().toString().substring(0, 8) + "@example.in";

    @AfterEach
    void reset() {
        clock.reset();
    }

    private MobileNumber personOfTheMailbox(Society society) {
        Member member = login.member(society, Set.of(Role.OWNER), MemberStatus.ACTIVE);
        owner.update("update person set email = ? where id = ?", mailbox, member.getPersonId());
        return member.getPerson().getMobile();
    }

    /** Asks for a code; the answer is always 202. True when the mail went out. */
    private boolean mailed(MobileNumber mobile, Device device) throws Exception {
        int before = sender.mailsTo(mailbox).size();
        String body = api.requestCode(mobile.e164(), TestLogin.randomAddress(), device).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        boolean armed = owner.queryForObject("select deliverable from login_code where id = ?::uuid", Boolean.class, JsonPath.<String>read(body, "$.codeRequestId"));
        assertThat(sender.mailsTo(mailbox)).hasSize(before + (armed ? 1 : 0));
        return armed;
    }

    /**
     * AC-B095.1, .2, .3: other people cause as many mails as they can. The known device of the person gets its code, and one more; no device that is not
     * known gets the 9th or the 10th; and the eleventh does not go out for anybody.
     */
    @Test
    void aKnownDeviceGetsItsCodeWhenOthersUsedUpTheMailbox() throws Exception {
        Society society = login.society();
        MobileNumber mine = personOfTheMailbox(society);
        api.requestCode(mine, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String code = sender.lastCodeTo(mailbox).orElseThrow();
        String mark = JsonPath.read(api.login(mine, code, "MOBILE").andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.deviceMark");
        clock.advance(Duration.ofHours(2));

        List<MobileNumber> others = IntStream.range(0, 4).mapToObj(i -> personOfTheMailbox(society)).toList();
        List<Boolean> mails = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            if (i % 4 == 0) {
                clock.advance(Duration.ofSeconds(61));
            }
            mails.add(mailed(others.get(i % 4), Device.UNKNOWN));
        }
        assertThat(mails.subList(0, 8)).containsOnly(true);
        assertThat(mails.subList(8, 12)).as("never a kept place").containsOnly(false);
        assertThat(mailed(mine, Device.UNKNOWN)).as("he himself on a device nobody knows").isFalse();
        clock.advance(Duration.ofSeconds(61));

        assertThat(mailed(mine, Device.phone(mark))).as("the 9th, on his own phone").isTrue();
        api.login(mine, sender.lastCodeTo(mailbox).orElseThrow(), "MOBILE", Device.phone(mark)).andExpect(status().isOk());
        assertThat(mailed(others.getFirst(), Device.phone(mark))).as("the mark counts for its own person only").isFalse();
        clock.advance(Duration.ofSeconds(61));
        assertThat(mailed(mine, Device.phone(mark))).as("the 10th").isTrue();
        clock.advance(Duration.ofSeconds(61));
        assertThat(mailed(mine, Device.phone(mark))).as("the total stays ten").isFalse();
        assertThat(owner.queryForObject("select coalesce(sum(sent), 0) from mail_daily_count where mail_class = 'LOGIN' and scope_id = ?", Integer.class, society.getId()))
                .as("a code without a mail takes no place of the society; the first login is one more").isEqualTo(11);

        clock.advance(Duration.ofMinutes(61));
        assertThat(mailed(others.getFirst(), Device.UNKNOWN)).as("an hour later").isTrue();
    }

    private static String hash() {
        return UUID.randomUUID().toString().replace("-", "").repeat(2);
    }

    private List<LoginPlace> take(String hash, boolean known, int times) {
        UUID society = UUID.randomUUID();
        return IntStream.range(0, times).mapToObj(i -> budget.takeForLoginCode(hash, society, known)).toList();
    }

    /**
     * The rule of design 5.4: at most ten in all, at most eight of them not known, in whatever order they come. When known devices have had their two, the other
     * eight are for everybody, as before; when they have had more, there are fewer for the others.
     */
    @Test
    void atMostTenInAllAndAtMostEightNotKnown() {
        String othersFirst = hash();
        assertThat(take(othersFirst, false, 9)).containsExactly(all(8, LoginPlace.TAKEN, LoginPlace.ADDRESS_LIMIT));
        assertThat(take(othersFirst, true, 3)).containsExactly(all(2, LoginPlace.TAKEN, LoginPlace.ADDRESS_LIMIT));

        String knownFirst = hash();
        assertThat(take(knownFirst, true, 2)).containsOnly(LoginPlace.TAKEN);
        assertThat(take(knownFirst, false, 9)).containsExactly(all(8, LoginPlace.TAKEN, LoginPlace.ADDRESS_LIMIT));
        assertThat(take(knownFirst, true, 1)).containsOnly(LoginPlace.ADDRESS_LIMIT);

        String knownOnly = hash();
        assertThat(take(knownOnly, true, 11)).containsExactly(all(10, LoginPlace.TAKEN, LoginPlace.ADDRESS_LIMIT));
        assertThat(take(knownOnly, false, 1)).containsOnly(LoginPlace.ADDRESS_LIMIT);

        assertThat(owner.queryForObject("select count(*) from mail_address_attempt where address_hash = ? and known", Integer.class, othersFirst)).isEqualTo(2);
        assertThat(owner.queryForObject("select count(*) from mail_address_attempt where address_hash = ? and not known", Integer.class, othersFirst)).isEqualTo(8);
    }

    private static LoginPlace[] all(int first, LoginPlace then, LoginPlace last) {
        LoginPlace[] places = new LoginPlace[first + 1];
        java.util.Arrays.fill(places, then);
        places[first] = last;
        return places;
    }

    /** AC-12.10: two servers at the same moment: together eight for requests that are not known and two for known ones, ten in all. */
    @Test
    void twoServersKeepTheTwoPlacesTogether() throws Exception {
        List<MailBudget> servers = List.of(new MailBudget(store, new NotificationEmailProperties(true, "", null), locks, clock, transactions),
                new MailBudget(store, new NotificationEmailProperties(true, "", null), locks, clock, transactions));
        for (int round = 0; round < 5; round++) {
            String hash = hash();
            UUID society = UUID.randomUUID();
            assertThat(take(hash, false, 7)).containsOnly(LoginPlace.TAKEN);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<LoginPlace>> calls = new ArrayList<>();
            try (ExecutorService threads = Executors.newFixedThreadPool(6)) {
                for (int i = 0; i < 12; i++) {
                    MailBudget server = servers.get(i % 2);
                    boolean known = i % 3 == 0;
                    calls.add(threads.submit(() -> {
                        go.await();
                        return server.takeForLoginCode(hash, society, known);
                    }));
                }
                go.countDown();
            }
            assertThat(calls.stream().map(Future::resultNow).filter(LoginPlace.TAKEN::equals)).hasSize(3);
            assertThat(owner.queryForObject("select count(*) from mail_address_attempt where address_hash = ? and not known", Integer.class, hash)).isLessThanOrEqualTo(8);
        }
    }
}
