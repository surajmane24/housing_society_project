package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static com.hsp.flat.ImportFiles.file;
import static com.hsp.flat.ImportFiles.flat;
import static com.hsp.flat.ImportFiles.hashOf;
import static com.hsp.flat.ImportFiles.resident;
import static com.hsp.flat.ImportFiles.rows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.service.LinkCommandService;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** F-003 BR-13, E-14: a failure in the middle of an import (after wings, flats and people are saved) saves nothing at all. */
class FlatImportAtomicIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();
    @MockitoSpyBean LinkCommandService commands;
    @Autowired PlatformTransactionManager tx;

    @Test
    void aFailureInTheMiddleSavesNothing() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String owner = TestLogin.randomMobile().e164();
        byte[] f = file(rows(flat("A", "Orchid", "1", 1, "2BHK", "Residential", 800, null, "Y"), flat("A", "2")),
                rows(resident("A", "1", "Owner", null, "Oscar Owner", owner, "Y", "01-01-2020")));
        String hash = hashOf(mvc, admin, f);
        // the method needs a running transaction (MANDATORY), also while it is being stubbed through the proxy
        new TransactionTemplate(tx).executeWithoutResult(s -> doThrow(new IllegalStateException("simulated failure after the people were saved")).when(commands)
                .importLinks(any(), any(), any(), any(), any()));
        try {
            ImportFiles.run(mvc, admin, f, hash).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            reset(commands);
        }
        UuidSociety s = new UuidSociety(admin);
        assertThat(jdbc.queryForObject("select count(*) from wing where society_id = ?", Long.class, s.id())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from flat where society_id = ?", Long.class, s.id())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from flat_link where society_id = ?", Long.class, s.id())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from person where mobile = ?", Long.class, owner)).as("the invited person is rolled back too").isZero();
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action in ('IMPORT', 'WING_CREATED', 'FLAT_CREATED', 'INVITE')", Long.class, s.id())).isZero();
        // and the same file works when nothing fails: the failure left no half-state behind
        ImportFiles.run(mvc, admin, f, hash).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from flat where society_id = ?", Long.class, s.id())).isEqualTo(2);
    }

    private record UuidSociety(LoggedIn admin) {
        java.util.UUID id() {
            return admin.society().getId();
        }
    }
}
