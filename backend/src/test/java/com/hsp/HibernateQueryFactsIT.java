package com.hsp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Security Tester, F-002 round 3 (SEC-22 deviation 1, SEC-24). Facts about Hibernate 7 that the query-text rules of
 * {@link GuardRails} rely on, kept as a test so that a Hibernate update that changes them is noticed:
 * an unknown function name goes straight to PostgreSQL (so refusing unlisted names is right), and the forms of
 * {@code com.hsp.knowngaps.Round3Examples} K05 to K09 are real HQL. Test code only: production code may not use the
 * entity manager (ADR-007).
 */
class HibernateQueryFactsIT extends AbstractIntegrationTest {

    @PersistenceContext EntityManager em;
    @Autowired TransactionTemplate tx;
    /** The application's own JdbcTemplate (app role, same connection as the transaction): the probe reads the setting the HQL left. */
    @Autowired JdbcTemplate appJdbc;
    @Autowired TestLogin login;

    /** Runs the HQL in society {@code s} and returns what {@code set_config} left in {@code hsp.probe}. */
    private String probe(Society s, String hql) {
        return SocietyContext.runAs(s.getId(), () -> tx.execute(status -> {
            em.createQuery(hql).getResultList();
            return appJdbc.queryForObject("select current_setting('hsp.probe', true)", String.class);
        }));
    }

    @Test
    void unknownFunctionNamesAndTheHiddenFormsReachTheDatabase() {
        Society a = login.society();
        login.member(a, Set.of(Role.OWNER), MemberStatus.ACTIVE);
        assertThat(probe(a, "select set_config('hsp.probe', 'plain', true)")).isEqualTo("plain");
        assertThat(probe(a, "select m.id from Member m where set_config('hsp.probe', 'where', true) is not null")).isEqualTo("where");
        assertThat(probe(a, "select pg_catalog.set_config('hsp.probe', 'qualified', true)")).isEqualTo("qualified");
        assertThat(probe(a, "select `set_config`('hsp.probe', 'backticks', true)")).isEqualTo("backticks");
        assertThat(probe(a, "select set_config/**/('hsp.probe', 'comment', true)")).isEqualTo("comment");
        assertThat(probe(a, "select sql('set_config(''hsp.probe'', ''sql'', true)')")).isEqualTo("sql");
        assertThat(probe(a, "select m.id from Member m where \"'\" <> '' and set_config('hsp.probe', 'quotes', true) is not null and \"'\" <> ''"))
                .isEqualTo("quotes");
    }

    @Test
    void entityNamesAreCaseSensitiveAndBackslashIsNoEscape() {
        Society a = login.society();
        // "from person" is refused, so the rule's capitalised "Person" covers what Hibernate accepts
        assertThatThrownBy(() -> probe(a, "select count(p) from person p")).hasMessageContaining("person");
        // a backslash does not escape a quote in HQL, so '\'' cannot hide text from the literal rule
        String text = SocietyContext.runAs(a.getId(), () -> tx.execute(s -> (String) em.createQuery("select 'a\\'").getSingleResult()));
        assertThat(text).isEqualTo("a\\");
    }

    @Test
    void aQueryOverASupertypeReadsEveryEntityBelowIt() {
        Society a = login.society();
        Society b = login.society();
        login.member(b, Set.of(Role.OWNER), MemberStatus.ACTIVE);
        // G12 is real in Hibernate 7: one count per entity, including Person and Society of all societies
        List<?> counts = SocietyContext.runAs(a.getId(), () -> tx.execute(s ->
                em.createQuery("select count(x) from com.hsp.common.entity.AuditedEntity x").getResultList()));
        assertThat(counts).hasSizeGreaterThan(1);
    }
}
