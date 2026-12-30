package com.hsp.flat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.export.ExportGate;
import com.hsp.common.export.ExportKind;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** B-085: the flat export has the limits of every export, together with all other files of the person. What it holds and who may make it: {@link FlatExportIT}. */
class FlatExportGateIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired ExportGate gate;
    private final JdbcTemplate owner = OwnerJdbc.template();

    private ResultActions export(LoggedIn who) throws Exception {
        return mvc.perform(get("/api/v1/flats/export").header("Authorization", who.bearer()));
    }

    private int counted(LoggedIn who) {
        return owner.queryForObject("select count(*) from export_attempt where member_id = ?", Integer.class, who.member().getId());
    }

    private List<String> audited(LoggedIn who) {
        return owner.queryForList("select target_type || ' ' || detail::text from audit_log where action = 'EXPORT' and society_id = ?", String.class, who.society().getId());
    }

    private <T> T whileAnotherFileIsMade(LoggedIn who, java.util.concurrent.Callable<T> meanwhile) {
        CurrentUser user = new CurrentUser(who.person().getId(), who.member().getId(), who.society().getId(), who.sessionId(), Set.of());
        return SocietyContext.runAs(who.society().getId(), () -> gate.guard(user, ExportKind.DUES, () -> {
            try (var other = java.util.concurrent.Executors.newSingleThreadExecutor()) {
                return other.submit(meanwhile).get();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }));
    }

    /** AC-B085.1: 29 files of other kinds and one flat export; the 31st is refused, one of a colleague is not. */
    @Test
    void theThirtyFirstFileOfTheHourIsRefused() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        owner.update("insert into export_attempt (id, society_id, member_id, made_at) select gen_random_uuid(), ?, ?, now() - interval '10 minutes' from generate_series(1, 29)",
                admin.society().getId(), admin.member().getId());
        export(admin).andExpect(status().isOk());
        assertThat(counted(admin)).isEqualTo(30);
        export(admin).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.retryAfterSeconds").isNumber())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("You made too many files in one hour")));
        assertThat(counted(admin)).isEqualTo(30);
        // AC-B085.3: the audit row of the flat export is the one it always had
        assertThat(audited(admin)).singleElement().asString().startsWith("flat_export ").contains("\"flats\": 0").contains("\"residents\": 0").contains("\"fullNumbers\": true")
                .doesNotContain("report").doesNotContain("format");
        export(login.active(admin.society(), Set.of(Role.TREASURER))).andExpect(status().isOk());
    }

    /** AC-B085.2. */
    @Test
    void aSecondFileAtTheSameMomentIsRefused() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        whileAnotherFileIsMade(admin, () -> export(admin).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EXPORT_IN_PROGRESS"))
                .andExpect(jsonPath("$.detail").value("Your last export is still being made. Please wait.")));
        assertThat(audited(admin)).isEmpty();
        assertThat(counted(admin)).as("the file that ran").isEqualTo(1);
        export(admin).andExpect(status().isOk());
    }

    /** Who may not export takes no place and gets no other answer than before. */
    @Test
    void withoutTheRightNothingIsCounted() throws Exception {
        LoggedIn committee = login.active(Set.of(Role.COMMITTEE_MEMBER));
        export(committee).andExpect(status().isForbidden());
        assertThat(counted(committee)).isZero();
    }
}
