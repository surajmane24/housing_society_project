package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.service.HmacHasher;
import com.hsp.auth.service.NetworkAddress;
import com.hsp.auth.service.OperatorPasses;
import com.hsp.auth.store.OperatorPassStore;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.HspException;
import com.hsp.common.security.OperatorAuthentication;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.AuthApi.Device;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * B-089 (AC-B089.1, .2, E-1; ADR-006 amendment of 2026-12-28): somebody else asks for codes for a number without end. The person still logs in, on a
 * device that knows him or, after the operator opened the number for one network address, from there. The command itself: {@code OperatorCommandIT}.
 */
class KeptOutIT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    @Autowired HmacHasher hasher;
    @Autowired OperatorPasses passes;
    @Autowired OperatorPassStore store;
    final JdbcTemplate owner = OwnerJdbc.template();

    private MobileNumber mobile;
    private Member member;

    @BeforeEach
    void aPerson() {
        mobile = TestLogin.randomMobile();
        member = login.member(login.society(), mobile, "Only Admin", Set.of(Role.SOCIETY_ADMIN), MemberStatus.ACTIVE);
    }

    @AfterEach
    void reset() {
        clock.reset();
    }

    private int ask(String address, Device device) throws Exception {
        return api.requestCode(mobile.e164(), address, device).andReturn().getResponse().getStatus();
    }

    /** The stranger: a new network address for every request, until he is refused. Returns how many codes he got. */
    private int strangerAsks() throws Exception {
        int got = 0;
        while (ask(TestLogin.randomAddress(), Device.UNKNOWN) == 202) {
            got++;
            clock.advance(Duration.ofSeconds(61));
        }
        return got;
    }

    /** He goes on for more than a day, every ten minutes, and takes every code of the number that comes free. */
    private void aDayAndMore() throws Exception {
        Instant end = clock.instant().plus(Duration.ofHours(27));
        int got = 0;
        while (clock.instant().isBefore(end)) {
            got += strangerAsks();
            clock.advance(Duration.ofMinutes(10));
        }
        assertThat(got).as("ten in the first day, and again what comes free").isGreaterThan(10);
        while (ask(TestLogin.randomAddress(), Device.UNKNOWN) == 202) {
            clock.advance(Duration.ofSeconds(61));
        }
    }

    private void open(String address) {
        SecurityContextHolder.getContext().setAuthentication(new OperatorAuthentication());
        try {
            SocietyContext.runAs(member.getSocietyId(), () -> passes.open(mobile, NetworkAddress.parse(address).orElseThrow()));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private String logIn(Device device) throws Exception {
        String body = api.login(mobile, sender.lastCode(mobile).orElseThrow(), "MOBILE", device).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.deviceMark");
    }

    private void usedUp() {
        for (int i = 0; i < 10; i++) {
            Timestamp at = Timestamp.from(clock.instant().minus(Duration.ofMinutes(70)));
            owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at) values (?, ?, ?, ?, false, 0, ?, ?)",
                    UUID.randomUUID(), hasher.mobileHash(mobile), hasher.networkHash(TestLogin.randomAddress()), hasher.hash("x" + UUID.randomUUID()), at, at);
        }
    }

    /** AC-B089.1: his phone knows him. After more than a day of requests of a stranger from many addresses he gets a code and logs in. */
    @Test
    void aKnownDeviceLogsInHoweverLongTheStrangerGoesOn() throws Exception {
        assertThat(ask(TestLogin.randomAddress(), Device.UNKNOWN)).isEqualTo(202);
        String mark = logIn(Device.UNKNOWN);
        clock.advance(Duration.ofSeconds(61));
        aDayAndMore();
        assertThat(ask(TestLogin.randomAddress(), Device.UNKNOWN)).as("on a device nobody knows").isEqualTo(429);
        assertThat(ask(TestLogin.randomAddress(), Device.phone(mark))).isEqualTo(202);
        assertThat(ask(TestLogin.randomAddress(), Device.UNKNOWN)).as("the stranger goes on").isEqualTo(429);
        assertThat(logIn(Device.phone(mark))).isEqualTo(mark);
    }

    /**
     * AC-B089.2, E-1: no device knows him. The operator opens the number for the address he read out: his next request gets a code and he logs in, while the
     * stranger goes on before, between and after. From every other address nothing changes, and with the login it is over.
     */
    @Test
    void afterTheCommandHeLogsInFromTheNamedAddressWhileTheStrangerGoesOn() throws Exception {
        aDayAndMore();
        String home = TestLogin.randomAddress();
        assertThat(ask(home, Device.UNKNOWN)).isEqualTo(429);
        open(home);
        assertThat(ask(TestLogin.randomAddress(), Device.UNKNOWN)).as("the stranger").isEqualTo(429);
        assertThat(ask(home, Device.UNKNOWN)).as("his next request").isEqualTo(202);
        assertThat(ask(TestLogin.randomAddress(), Device.UNKNOWN)).as("the stranger").isEqualTo(429);
        String mark = logIn(Device.UNKNOWN);
        assertThat(owner.queryForObject("select count(*) from operator_pass where person_id = ?", Integer.class, member.getPersonId())).as("over with the first login").isZero();
        clock.advance(Duration.ofSeconds(61));
        assertThat(ask(home, Device.UNKNOWN)).isEqualTo(429);
        assertThat(ask(home, Device.phone(mark))).as("from now on this device knows him").isEqualTo(202);
    }

    /** D-25: thirty minutes, to the second; one address; the reserve of three is shared with the known devices; the mail places kept for known requests are for him too. */
    @Test
    void aPassGivesWhatAKnownDeviceGetsAndNothingMore() throws Exception {
        assertThat(ask(TestLogin.randomAddress(), Device.UNKNOWN)).isEqualTo(202);
        String mark = logIn(Device.UNKNOWN);
        clock.advance(Duration.ofHours(2));
        usedUp();
        String home = TestLogin.randomAddress();
        open(home);
        // the mailbox had its eight codes for others in this hour
        for (int i = 0; i < 8; i++) {
            owner.update("insert into mail_address_attempt (id, address_hash, purpose, created_at) values (?, ?, 'LOGIN', ?)", UUID.randomUUID(),
                    hasher.hash("email:" + TestPeople.emailOf(mobile)), Timestamp.from(clock.instant().minusSeconds(600)));
        }
        int before = sender.count(mobile);
        assertThat(ask(home, Device.UNKNOWN)).isEqualTo(202);
        assertThat(sender.count(mobile)).as("AC-B095.1 for a request from an opened address").isEqualTo(before + 1);
        assertThat(ask(home, Device.UNKNOWN)).as("60 seconds apart").isEqualTo(429);
        clock.advance(Duration.ofSeconds(61));
        assertThat(ask(TestLogin.randomAddress(), Device.phone(mark))).isEqualTo(202);
        clock.advance(Duration.ofSeconds(61));
        assertThat(ask(home, Device.UNKNOWN)).isEqualTo(202);
        clock.advance(Duration.ofSeconds(61));
        assertThat(ask(home, Device.UNKNOWN)).as("three in 24 hours over devices and passes together").isEqualTo(429);
        open(home);
        assertThat(ask(home, Device.UNKNOWN)).as("a second pass gives no new reserve").isEqualTo(429);
        assertThat(ask(TestLogin.randomAddress(), Device.phone(mark))).isEqualTo(429);
    }

    @Test
    void aPassEndsAfterThirtyMinutesAndIsForOneAddress() throws Exception {
        usedUp();
        String home = "203.0.113.7";
        open(home);
        assertThat(ask("203.0.113.8", Device.UNKNOWN)).as("the neighbour address").isEqualTo(429);
        clock.advance(Duration.ofMinutes(30).minusSeconds(5));
        assertThat(ask(home, Device.UNKNOWN)).isEqualTo(202);
        clock.advance(Duration.ofSeconds(61));
        assertThat(ask(home, Device.UNKNOWN)).as("the thirty minutes are over").isEqualTo(429);
        // the command given again, for another address: only that one is open now
        open(home);
        String other = "2001:db8:1:2::7";
        open(other);
        assertThat(ask(home, Device.UNKNOWN)).as("a number is open for one address at a time").isEqualTo(429);
        assertThat(ask("2001:db8:1:2:ffff::1", Device.UNKNOWN)).as("IPv6 counts as its /64 network").isEqualTo(202);
        clock.advance(Duration.ofSeconds(61));
        assertThat(ask("2001:db8:1:3::7", Device.UNKNOWN)).isEqualTo(429);
    }

    /** The pass of one number does nothing for another number from the same address, and the limits of that address hold. */
    @Test
    void aPassIsForOneNumberAndLiftsNoOtherLimit() throws Exception {
        usedUp();
        String home = TestLogin.randomAddress();
        open(home);
        MobileNumber mine = mobile;
        mobile = TestLogin.randomMobile();
        login.member(login.society(), mobile, "Neighbour", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        usedUp();
        assertThat(ask(home, Device.UNKNOWN)).as("another number").isEqualTo(429);
        mobile = mine;
        for (int i = 0; i < 20; i++) {
            owner.update("insert into login_failure (id, address_hash, created_at) values (?, ?, ?)", UUID.randomUUID(), hasher.networkHash(home),
                    Timestamp.from(clock.instant().minusSeconds(60)));
        }
        assertThat(ask(home, Device.UNKNOWN)).as("too many wrong codes from this address").isEqualTo(429);
    }

    /** Nobody can be let in who may not log in: an ended access, an expired invite, no address for a code. Nothing is written then. */
    @Test
    void theNumberOfSomebodyWhoCannotLogInIsNotOpened() {
        owner.update("update society_member set status = 'DEACTIVATED' where id = ?", member.getId());
        assertThatThrownBy(() -> open("203.0.113.7")).isInstanceOf(HspException.class).hasMessageContaining("cannot log in");
        owner.update("update society_member set status = 'ACTIVE' where id = ?", member.getId());
        TestPeople.withoutAddress(owner, member.getPersonId());
        assertThatThrownBy(() -> open("203.0.113.7")).isInstanceOf(HspException.class).hasMessageContaining("change-email");
        assertThat(owner.queryForObject("select count(*) from operator_pass where person_id = ?", Integer.class, member.getPersonId())).isZero();
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'NUMBER_FREED' and target_id = ?", Integer.class, member.getPersonId())).isZero();
    }

    /** Only keyed hashes are stored; a pass is deleted a day after its end, not before. */
    @Test
    void onlyHashesAreStoredAndForADayOnly() {
        open("203.0.113.7");
        assertThat(owner.queryForObject("select p::text from operator_pass p where person_id = ?", String.class, member.getPersonId()))
                .contains(hasher.mobileHash(mobile)).doesNotContain(mobile.e164().substring(3)).doesNotContain("203.0.113");
        owner.update("update operator_pass set created_at = now() - interval '25 hours', expires_at = now() - interval '23 hours' where person_id = ?", member.getPersonId());
        store.purge();
        assertThat(owner.queryForObject("select count(*) from operator_pass where person_id = ?", Integer.class, member.getPersonId())).isEqualTo(1);
        owner.update("update operator_pass set expires_at = now() - interval '24 hours 1 minute' where person_id = ?", member.getPersonId());
        store.purge();
        assertThat(owner.queryForObject("select count(*) from operator_pass where person_id = ?", Integer.class, member.getPersonId())).isZero();
    }
}
