package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.auth.dto.ClientType;
import com.hsp.auth.service.HmacHasher;
import com.hsp.auth.service.LoginCodeService;
import com.hsp.auth.service.LoginCodeService.LoginOutcome;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.ActionLimit;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.MemberStatus;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-025 AC-12.10: the limits hold when a server starts again and when two servers run. The second server is a second set of the service objects, which
 * share nothing but the database with the first. The last place at the same moment for the actions of people: {@code AdminLimitIT}, {@code FamilyLimitIT}.
 */
class LimitsAcrossServersIT extends AbstractIntegrationTest {

    @Autowired AutowireCapableBeanFactory beans;
    @Autowired LoginCodeService first;
    @Autowired ActionLimiter firstLimiter;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    @Autowired HmacHasher hasher;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();
    private LoginCodeService second;

    @BeforeEach
    void secondServer() {
        second = beans.createBean(LoginCodeService.class);
        assertThat(second).isNotSameAs(first);
    }

    @AfterEach
    void reset() {
        clock.reset();
    }

    private MobileNumber person() {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        return m;
    }

    private boolean asked(LoginCodeService server, MobileNumber m, String address, String mark) {
        try {
            server.requestCode(m, address, mark);
            return true;
        } catch (HspException e) {
            assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED);
            return false;
        } finally {
            clock.advance(Duration.ofSeconds(61));
        }
    }

    @Test
    void theCodesOfANumberFromOneAddress() {
        MobileNumber m = person();
        String address = TestLogin.randomAddress();
        assertThat(List.of(asked(first, m, address, null), asked(second, m, address, null), asked(first, m, address, null))).containsOnly(true);
        assertThat(asked(second, m, address, null)).isFalse();
        assertThat(asked(first, m, address, null)).isFalse();
    }

    /** The mark that one server gave is known to the other, and the three places of the reserve are the same three. */
    @Test
    void theReserveOfAKnownDevice() {
        MobileNumber m = person();
        var code = first.requestCode(m, TestLogin.randomAddress(), null);
        LoginOutcome outcome = first.login(code.codeRequestId(), m, sender.lastCode(m).orElseThrow(), ClientType.MOBILE, TestLogin.randomAddress(), null);
        String mark = ((LoginOutcome.Success) outcome).deviceMark();
        clock.advance(Duration.ofMinutes(70));
        for (int i = 0; i < 9; i++) {
            assertThat(asked(i % 2 == 0 ? first : second, m, TestLogin.randomAddress(), null)).as("request " + (i + 2)).isTrue();
            clock.advance(Duration.ofMinutes(15));
        }
        assertThat(asked(second, m, TestLogin.randomAddress(), null)).as("ten of a day are used").isFalse();
        assertThat(List.of(asked(second, m, TestLogin.randomAddress(), mark), asked(first, m, TestLogin.randomAddress(), mark), asked(second, m, TestLogin.randomAddress(), mark)))
                .containsOnly(true);
        assertThat(asked(first, m, TestLogin.randomAddress(), mark)).isFalse();
        assertThat(asked(second, m, TestLogin.randomAddress(), mark)).isFalse();
    }

    /** The last of the 30 requests of an address in an hour, wanted for six numbers on two servers at the same moment. */
    @Test
    void theLastPlaceOfAnAddressIsTakenOnce() throws Exception {
        String address = TestLogin.randomAddress();
        Timestamp at = Timestamp.from(clock.instant().minus(Duration.ofMinutes(20)));
        for (int i = 0; i < 29; i++) {
            owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at) values (?, ?, ?, ?, false, 0, ?, ?)",
                    UUID.randomUUID(), hasher.mobileHash(TestLogin.randomMobile()), hasher.hash("address:" + HmacHasher.addressKey(address)), hasher.hash("x" + i), at, at);
        }
        List<Callable<Boolean>> all = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            LoginCodeService server = i % 2 == 0 ? first : second;
            all.add(() -> {
                try {
                    server.requestCode(TestLogin.randomMobile(), address, null);
                    return true;
                } catch (HspException e) {
                    return false;
                }
            });
        }
        int accepted = 0;
        try (var pool = Executors.newFixedThreadPool(6)) {
            for (Future<Boolean> f : pool.invokeAll(all)) {
                accepted += f.get() ? 1 : 0;
            }
        }
        assertThat(accepted).isEqualTo(1);
    }

    /** The counter behind the 50 actions of a Society Admin, the family tries and the changes of the own address. */
    @Test
    void theActionsOfAPerson() {
        ActionLimiter other = beans.createBean(ActionLimiter.class);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        ActionLimit limit = new ActionLimit("ADMIN_ACTIONS", "PEOPLE_ADMIN", "PEOPLE_ADMIN_NOTED", AuditAction.ADMIN_LIMIT_REACHED, 4, Duration.ofHours(1));
        SocietyContext.runAs(admin.society().getId(), () -> {
            for (ActionLimiter server : List.of(firstLimiter, other, firstLimiter, other)) {
                tx.executeWithoutResult(s -> server.take(admin.society().getId(), admin.member().getId(), limit));
            }
            for (ActionLimiter server : List.of(firstLimiter, other)) {
                assertThatThrownBy(() -> tx.executeWithoutResult(s -> server.take(admin.society().getId(), admin.member().getId(), limit))).isInstanceOf(HspException.class);
            }
            return null;
        });
    }
}
