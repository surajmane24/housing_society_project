package com.hsp.common.limit;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/** Gate G-1, B-004: the time in {@code Retry-After} is the truth, and what a refused person goes on asking for costs nobody a place. */
class LimitWindowTesterIT extends AbstractIntegrationTest {

    @Autowired RequestLimits limits;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;

    @AfterEach
    void reset() {
        clock.reset();
    }

    /** The refusal, or empty when the request was accepted. */
    private Optional<HspException> ask(LoggedIn who, LimitedRequest request) {
        CurrentUser user = new CurrentUser(who.person().getId(), who.member().getId(), who.society().getId(), who.sessionId(), Set.of());
        try {
            SocietyContext.runAs(who.society().getId(), () -> limits.take(user, request));
            return Optional.empty();
        } catch (HspException e) {
            return Optional.of(e);
        }
    }

    /** AC-B004.11, "the time to try again": two seconds before it the person is refused, at that time he is not. */
    @ParameterizedTest
    @CsvSource({"BILL_RUN_PREVIEW, BILLRUN_PREVIEW, 6, 60", "READS, READS, 120, 60", "FLAT_IMPORT_PREVIEW, IMPORT_PREVIEW, 20, 600", "FLAT_IMPORT, IMPORT_RUN, 10, 600",
            "STATEMENT_FILE, STMT_FILE, 60, 3600", "STATEMENT_ROWS, STMT_ROWS, 120, 600", "STATEMENT_MATCH, STMT_MATCH, 20, 60", "STATEMENT_RECORD, STMT_RECORD, 10, 60"})
    void theTimeToTryAgainIsTheRealOne(LimitedRequest request, String action, int places, long window) {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LimitRows.add(admin, action, 1, clock.instant(), Duration.ofSeconds(window / 2));
        LimitRows.add(admin, action, places - 1, clock.instant(), Duration.ofSeconds(1));
        HspException refusal = ask(admin, request).orElseThrow();
        long wait = (Long) refusal.properties().get("retryAfterSeconds");
        assertThat(wait).isBetween(window / 2 - 1, window / 2 + 1);
        clock.advance(Duration.ofSeconds(wait - 2));
        assertThat(ask(admin, request)).as("2 seconds too early").isPresent();
        clock.advance(Duration.ofSeconds(2));
        assertThat(ask(admin, request)).as("after the time that was named").isEmpty();
        assertThat(ask(admin, request)).as("only one place has come free").isPresent();
    }

    /** One person who never stops cannot use up the places of his society: 20 of the 60 are his, the refused ones count for nobody. */
    @Test
    void aRefusedPersonTakesNoPlaceOfHisSociety() {
        LoggedIn greedy = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (int i = 1; i <= 80; i++) {
            assertThat(ask(greedy, LimitedRequest.FLAT_IMPORT_PREVIEW).isEmpty()).as("request " + i).isEqualTo(i <= 20);
        }
        LoggedIn colleague = login.active(greedy.society(), Set.of(Role.SOCIETY_ADMIN));
        for (int i = 1; i <= 20; i++) {
            assertThat(ask(colleague, LimitedRequest.FLAT_IMPORT_PREVIEW)).as("colleague " + i).isEmpty();
        }
        LoggedIn third = login.active(greedy.society(), Set.of(Role.SOCIETY_ADMIN));
        for (int i = 1; i <= 20; i++) {
            assertThat(ask(third, LimitedRequest.FLAT_IMPORT_PREVIEW)).as("third " + i).isEmpty();
        }
        assertThat(ask(login.active(greedy.society(), Set.of(Role.SOCIETY_ADMIN)), LimitedRequest.FLAT_IMPORT_PREVIEW).orElseThrow().properties()).containsEntry("limit", "flat-import-preview-society");
    }
}
