package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * F-024 tester (extra, AC-5.5, AC-2.3): odd arguments to the seven narrow functions (null, empty, injection text, a huge array) give
 * a plain "nothing" answer and never an error or a leak; a role with no grant cannot call any function of {@code hsp_rls} nor read the key.
 */
class NarrowPathsEdgeCasesIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate appJdbc;
    @Autowired DataSource appDataSource;
    @Autowired RlsFixture fixture;
    final JdbcTemplate owner = OwnerJdbc.template();

    @Test
    void oddArgumentsGiveNothingAndNoError() throws Exception {
        RlsFixture.Data a = fixture.society("EA");
        assertThat(appJdbc.queryForObject("select hsp_rls.mobile_in_use(null)", Boolean.class)).isFalse();
        assertThat(appJdbc.queryForObject("select hsp_rls.mobile_in_use('')", Boolean.class)).isFalse();
        assertThat(appJdbc.queryForObject("select hsp_rls.mobile_in_use(?)", Boolean.class, "' or '1'='1")).isFalse();
        assertThat(appJdbc.queryForObject("select hsp_rls.mobile_in_use(?)", Boolean.class, a.tenantMobile())).isTrue();
        assertThat(appJdbc.queryForList("select * from hsp_rls.access_by_mobile(null, now())")).isEmpty();
        assertThat(appJdbc.queryForList("select * from hsp_rls.access_by_mobile(?, now())", "%")).isEmpty();
        assertThat(appJdbc.queryForList("select * from hsp_rls.access_by_member(null, now())")).isEmpty();
        assertThat(appJdbc.queryForList("select * from hsp_rls.access_by_member(?, null)", UUID.randomUUID())).isEmpty();
        assertThat(appJdbc.queryForObject("select hsp_rls.record_login(null, now())", Integer.class)).isZero();
        assertThat(appJdbc.queryForObject("select hsp_rls.record_login(?, now())", Integer.class, UUID.randomUUID())).isZero();
        assertThat(appJdbc.queryForObject("select hsp_rls.society_of_mobile(null)", UUID.class)).isNull();
        assertThat(appJdbc.queryForObject("select hsp_rls.society_of_mobile(?)", UUID.class, a.tenantMobile())).isEqualTo(a.societyId());
        assertThat(appJdbc.queryForObject("select hsp_rls.any_society_exists()", Boolean.class)).isTrue();
        assertThat(appJdbc.queryForList("select * from hsp_rls.mobiles_in_use(array[]::text[])")).isEmpty();
        assertThat(appJdbc.queryForList("select * from hsp_rls.mobiles_in_use(null)")).isEmpty();
        assertThat(appJdbc.queryForList("select * from hsp_rls.mobiles_in_use(array[null, ?]::text[])", String.class, a.tenantMobile())).containsExactly(a.tenantMobile());
        List<String> many = appJdbc.queryForList("select * from hsp_rls.mobiles_in_use((select array_agg('+1555' || (1000000 + g)::text) from generate_series(1, 20000) g))", String.class);
        assertThat(many).isEmpty();
    }

    @Test
    void recordLoginChangesOnlyTheLoginTimesAndNotTheVersion() throws Exception {
        RlsFixture.Data a = fixture.society("EB");
        var before = owner.queryForMap("select version, status, roles::text r, updated_at from society_member where id = ?", a.tenantMemberId());
        assertThat(appJdbc.queryForObject("select hsp_rls.record_login(?, now())", Integer.class, a.tenantMemberId())).isEqualTo(1);
        var after = owner.queryForMap("select version, status, roles::text r, updated_at, last_login_at from society_member where id = ?", a.tenantMemberId());
        assertThat(after.get("version")).isEqualTo(before.get("version"));
        assertThat(after.get("status")).isEqualTo(before.get("status"));
        assertThat(after.get("r")).isEqualTo(before.get("r"));
        assertThat(after.get("last_login_at")).isNotNull();
    }

    @Test
    void aRoleWithNoGrantCannotCallThePrivateSchemaOrReadTheKey() throws Exception {
        String url;
        try (Connection c = appDataSource.getConnection()) {
            url = c.getMetaData().getURL();
        }
        owner.execute("create role qa_nogrant login password 'qa_nogrant_pw'");
        try (Connection c = DriverManager.getConnection(url, "qa_nogrant", "qa_nogrant_pw"); Statement st = c.createStatement()) {
            for (String sql : List.of("select hsp_rls.mobile_in_use('x')", "select hsp_rls.any_society_exists()", "select hsp_rls.mac('x')",
                    "select hsp_rls.current_society()", "select key from hsp_rls.binding_key", "select count(*) from person")) {
                assertThatThrownBy(() -> st.execute(sql)).isInstanceOf(SQLException.class).hasMessageContaining("permission denied");
            }
        } finally {
            owner.execute("drop role qa_nogrant");
        }
    }
}
