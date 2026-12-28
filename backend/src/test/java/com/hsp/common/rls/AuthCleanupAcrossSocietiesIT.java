package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.auth.service.AuthCleanupJob;
import com.hsp.auth.store.LoginCodeStore;
import com.hsp.auth.store.SessionStore;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** F-024 AC-7.2 (X-8): the nightly clean-up runs with no society in its thread and removes the old rows of every society (login tables have no row-level security). */
class AuthCleanupAcrossSocietiesIT extends AbstractIntegrationTest {

    @Autowired LoginCodeStore codes;
    @Autowired SessionStore sessions;
    @Autowired com.hsp.common.limit.ActionTries actionTries;
    @Autowired com.hsp.auth.store.KnownDeviceStore knownDevices;
    @Autowired com.hsp.auth.store.OperatorPassStore operatorPasses;

    @Autowired
    com.hsp.common.ops.OperatorWarningStore operatorWarnings;
    @Autowired Clock clock;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    @Test
    void cleanUpRemovesOldRowsOfEverySociety() {
        Instant now = clock.instant();
        Instant old = now.minus(Duration.ofDays(40));
        Instant oldCode = now.minus(Duration.ofHours(60));
        var a = login.active(Set.of(Role.SOCIETY_ADMIN));
        var b = login.active(Set.of(Role.SOCIETY_ADMIN));
        String tag = UUID.randomUUID().toString().substring(0, 8);
        // old rows: a code, a failure, an old expired session with a renewal token, for each society
        UUID[] oldSessions = new UUID[2];
        UUID[] keptSessions = new UUID[2];
        int i = 0;
        for (var who : java.util.List.of(a, b)) {
            codes.insert(UUID.randomUUID(), "mh-old-" + tag + i, "ah-" + tag, "ch", oldCode, oldCode.plusSeconds(300), false);
            codes.insert(UUID.randomUUID(), "mh-new-" + tag + i, "ah-" + tag, "ch", now, now.plusSeconds(300), false);
            codes.insertFailure("fh-old-" + tag + i, oldCode);
            codes.insertFailure("fh-new-" + tag + i, now);
            oldSessions[i] = UUID.randomUUID();
            sessions.insert(oldSessions[i], who.person().getId(), who.member().getId(), who.society().getId(), "WEB", old, old.plus(Duration.ofDays(5)), null);
            sessions.insertToken(UUID.randomUUID(), oldSessions[i], "th-old-" + tag + i, null, old);
            keptSessions[i] = who.sessionId();
            i++;
        }
        assertThat(count("login_session where id in (?, ?)", oldSessions[0], oldSessions[1])).isEqualTo(2);
        assertThat(com.hsp.common.tenancy.SocietyContext.current()).isNull();

        int removed = new AuthCleanupJob(codes, sessions, actionTries, knownDevices, operatorPasses, operatorWarnings, clock).run();

        assertThat(removed).isGreaterThanOrEqualTo(2 + 2 + 2);
        assertThat(count("login_code where mobile_hash like ?", "mh-old-" + tag + "%")).isZero();
        assertThat(count("login_code where mobile_hash like ?", "mh-new-" + tag + "%")).isEqualTo(2);
        assertThat(count("login_failure where address_hash like ?", "fh-old-" + tag + "%")).isZero();
        assertThat(count("login_failure where address_hash like ?", "fh-new-" + tag + "%")).isEqualTo(2);
        assertThat(count("login_session where id in (?, ?)", oldSessions[0], oldSessions[1])).isZero();
        assertThat(count("refresh_token where token_hash like ?", "th-old-" + tag + "%")).isZero();
        assertThat(count("login_session where id in (?, ?)", keptSessions[0], keptSessions[1])).isEqualTo(2);
    }

    private long count(String fromWhere, Object... args) {
        return owner.queryForObject("select count(*) from " + fromWhere, Long.class, args);
    }
}
