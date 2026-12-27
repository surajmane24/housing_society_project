package com.hsp.common.limit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * B-004 (AC-B004.10, .11): what every limit of an address has in common. A second server, and a server after a restart, are a second set of the objects that share
 * nothing but the database with the first (as in {@code LimitsAcrossServersIT}). Each limit has a test of its own in its feature.
 */
class RequestLimitIT extends AbstractIntegrationTest {

    private static final String PREVIEW = "/api/v1/bill-runs/preview?month=2026-01";

    @Autowired AutowireCapableBeanFactory beans;
    @Autowired RequestLimits first;
    @Autowired LimitProperties properties;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    @Autowired MockMvc mvc;
    @Autowired TransactionTemplate tx;

    @AfterEach
    void reset() {
        clock.reset();
    }

    private RequestLimits anotherServer() {
        return new RequestLimits(beans.createBean(ActionLimiter.class), properties);
    }

    private static CurrentUser user(LoggedIn in) {
        return new CurrentUser(in.person().getId(), in.member().getId(), in.society().getId(), in.sessionId(), Set.of());
    }

    private static boolean taken(RequestLimits server, LoggedIn who, LimitedRequest request) {
        try {
            SocietyContext.runAs(who.society().getId(), () -> server.take(user(who), request));
            return true;
        } catch (HspException e) {
            assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED);
            return false;
        }
    }

    private ResultActions preview(LoggedIn who, String language) throws Exception {
        return mvc.perform(get(PREVIEW).header("Authorization", who.bearer()).header("Accept-Language", language));
    }

    @Test
    void theCountIsTheSameOnAnotherServerAndAfterARestart() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (int i = 0; i < 6; i++) {
            assertThat(taken(i % 2 == 0 ? first : anotherServer(), admin, LimitedRequest.BILL_RUN_PREVIEW)).as("request " + (i + 1)).isTrue();
        }
        assertThat(taken(first, admin, LimitedRequest.BILL_RUN_PREVIEW)).isFalse();
        assertThat(taken(anotherServer(), admin, LimitedRequest.BILL_RUN_PREVIEW)).isFalse();
        assertThat(taken(first, admin, LimitedRequest.REMINDER_PREVIEW)).as("another limit has a count of its own").isTrue();
    }

    @Test
    void theLastPlaceOfAPersonAndOfASocietyIsTakenOnce() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LimitRows.add(admin, "BILLRUN_PREVIEW", 5, clock.instant(), Duration.ofSeconds(20));
        assertThat(atOnce(LimitedRequest.BILL_RUN_PREVIEW, List.of(admin, admin, admin, admin, admin, admin))).isEqualTo(1);
        assertThat(LimitRows.counted(admin, "BILLRUN_PREVIEW")).isEqualTo(6);

        List<LoggedIn> six = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            six.add(login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN)));
        }
        LimitRows.add(admin, "IMPORT_RUN", 29, clock.instant(), Duration.ofMinutes(30));
        assertThat(atOnce(LimitedRequest.FLAT_IMPORT, six)).as("six people, one place left for the society").isEqualTo(1);
        assertThat(LimitRows.recorded(admin.society().getId())).as("one record for each limit and window").containsExactly("bill-run-preview", "flat-import-society");
    }

    /** Six requests at the same moment, in turn to two servers; the refusals are recorded as the error handler does it. */
    private int atOnce(LimitedRequest request, List<LoggedIn> people) throws Exception {
        RequestLimits second = anotherServer();
        List<Callable<Boolean>> all = new ArrayList<>();
        for (int i = 0; i < people.size(); i++) {
            LoggedIn who = people.get(i);
            RequestLimits server = i % 2 == 0 ? first : second;
            all.add(() -> SocietyContext.runAs(who.society().getId(), () -> {
                try {
                    server.take(user(who), request);
                    return true;
                } catch (ActionLimitReached e) {
                    e.afterRollback();
                    return false;
                }
            }));
        }
        int accepted = 0;
        try (var pool = Executors.newFixedThreadPool(all.size())) {
            for (Future<Boolean> f : pool.invokeAll(all)) {
                accepted += f.get() ? 1 : 0;
            }
        }
        return accepted;
    }

    @Test
    void theRefusalNamesTheLimitAndTheTimeInTheLanguageOfThePersonAndIsRecordedOnce() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LimitRows.add(admin, "BILLRUN_PREVIEW", 6, clock.instant(), Duration.ofSeconds(10));
        Map<String, String> texts = Map.of("en", "Too many requests. Please wait a minute and try again.", "hi", "बहुत ज़्यादा अनुरोध। कृपया एक मिनट रुककर फिर कोशिश करें।", "mr",
                "खूप जास्त विनंत्या. कृपया एक मिनिट थांबून पुन्हा प्रयत्न करा.");
        for (var text : texts.entrySet()) {
            String seconds = preview(admin, text.getKey()).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                    .andExpect(jsonPath("$.limit").value("bill-run-preview")).andExpect(jsonPath("$.detail").value(text.getValue())).andExpect(header().exists("Retry-After"))
                    .andReturn().getResponse().getHeader("Retry-After");
            assertThat(Integer.parseInt(seconds)).isBetween(1, 51);
        }
        assertThat(LimitRows.counted(admin, "BILLRUN_PREVIEW")).as("a refused request takes no place").isEqualTo(6);
        assertThat(LimitRows.recorded(admin.society().getId())).containsExactly("bill-run-preview");
        clock.advance(Duration.ofSeconds(52));
        assertThat(preview(admin, "en").andReturn().getResponse().getStatus()).isNotEqualTo(429);
    }

    /** The count comes after the permission check: nobody without the permission can use up a place of the society, and he hears 403, not 429. */
    @Test
    void aPersonWithoutThePermissionUsesNoPlace() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn resident = login.active(admin.society(), Set.of(Role.OWNER));
        for (int i = 0; i < 8; i++) {
            preview(resident, "en").andExpect(status().isForbidden());
        }
        mvc.perform(get(PREVIEW)).andExpect(status().isUnauthorized());
        assertThat(LimitRows.counted(resident, "BILLRUN_PREVIEW")).isZero();
        assertThat(LimitRows.recorded(admin.society().getId())).isEmpty();
    }

    /** Inside the transaction of the work a refusal or an error would take the count back. */
    @Test
    void theCountNeedsATransactionOfItsOwn() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        assertThatThrownBy(() -> SocietyContext.runAs(admin.society().getId(), () -> tx.executeWithoutResult(s -> first.take(user(admin), LimitedRequest.READS))))
                .isInstanceOf(IllegalStateException.class);
    }
}
