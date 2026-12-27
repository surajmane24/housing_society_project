package com.hsp.flat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.limit.LimitRows;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** AC-B004.1: the three addresses of the flat import, each with a limit of its own for the person and for the society. */
class FlatImportLimitIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;

    enum Address {
        PREVIEW("flat-import-preview", "IMPORT_PREVIEW", 20, 60),
        IMPORT("flat-import", "IMPORT_RUN", 10, 30),
        ERROR_FILE("flat-import-error-file", "IMPORT_ERRFILE", 20, 60);

        final String limit;
        final String action;
        final int person;
        final int society;

        Address(String limit, String action, int person, int society) {
            this.limit = limit;
            this.action = action;
            this.person = person;
            this.society = society;
        }
    }

    @AfterEach
    void reset() {
        clock.reset();
    }

    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private LoggedIn colleague(LoggedIn admin) {
        return login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN));
    }

    private ResultActions call(Address address, LoggedIn who) throws Exception {
        byte[] file = ImportFiles.file(ImportFiles.rows(ImportFiles.flat("A", "1")), ImportFiles.rows());
        return switch (address) {
            case PREVIEW -> ImportFiles.preview(mvc, who, file);
            case IMPORT -> ImportFiles.run(mvc, who, file, "0".repeat(64)); // the wrong hash: counted all the same, and nothing is imported
            case ERROR_FILE -> ImportFiles.errorFile(mvc, who, file);
        };
    }

    private void accepted(Address address, LoggedIn who) throws Exception {
        int before = LimitRows.counted(who, address.action);
        assertThat(call(address, who).andReturn().getResponse().getStatus()).isNotEqualTo(429);
        assertThat(LimitRows.counted(who, address.action)).isEqualTo(before + 1);
    }

    private void refused(Address address, LoggedIn who, String limit) throws Exception {
        call(address, who).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.limit").value(limit))
                .andExpect(header().exists("Retry-After"));
    }

    @ParameterizedTest
    @EnumSource
    void thePersonAndTheSociety(Address address) throws Exception {
        LoggedIn admin = admin();
        LimitRows.add(admin, address.action, address.person - 1, clock.instant(), Duration.ofMinutes(5));
        accepted(address, admin);
        refused(address, admin, address.limit);
        accepted(address, colleague(admin));
        for (Address other : Address.values()) {
            if (other != address) {
                accepted(other, admin); // the three do not share their places
            }
        }

        LoggedIn third = colleague(admin);
        LimitRows.add(third, address.action, address.society - address.person - 2, clock.instant(), Duration.ofMinutes(30));
        accepted(address, colleague(admin)); // the last place of the society
        LoggedIn fresh = colleague(admin);
        refused(address, fresh, address.limit + "-society");
        assertThat(LimitRows.counted(fresh, address.action)).isZero();
        accepted(address, admin());
        assertThat(LimitRows.recorded(admin.society().getId())).containsExactly(address.limit, address.limit + "-society");

        clock.advance(Duration.ofMinutes(31)); // the rows of the third are older than an hour
        accepted(address, new LoggedIn(admin.society(), admin.person(), admin.member(), null, login.login(admin.member(), "WEB").bearer()));
    }

    @ParameterizedTest
    @EnumSource
    void aPersonWithoutThePermissionUsesNoPlace(Address address) throws Exception {
        LoggedIn treasurer = login.active(Set.of(Role.TREASURER));
        call(address, treasurer).andExpect(status().isForbidden());
        assertThat(LimitRows.counted(treasurer, address.action)).isZero();
        assertThat(OwnerJdbc.template().queryForObject("select count(*) from flat where society_id = ?", Integer.class, treasurer.society().getId())).isZero();
    }
}
