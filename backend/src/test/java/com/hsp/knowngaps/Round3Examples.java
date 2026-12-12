package com.hsp.knowngaps;

import com.hsp.people.entity.Member;
import jakarta.persistence.Column;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.HQLSelect;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.springframework.core.annotation.AliasFor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Query;
import org.springframework.web.servlet.HttpServletBean;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.AbstractController;
import org.springframework.web.servlet.resource.DefaultServletHttpRequestHandler;

/**
 * Security Tester, F-002 round 3 (SEC-24 of {@code 05-security-report.md}): variants of the SEC-22 cases that pass every
 * rule of {@code GuardRails} today. {@link com.hsp.GuardRailRound3KnownGapsTest} records each one as a known gap. K13 and
 * K17 are in {@code com.hsp.people.knowngaps}, because inside the people package the type rule does not help.
 *
 * <p>Proof that the query forms reach the database: Hibernate 7.4 and Spring Data run them (round 3, R3.2), and
 * {@code com.hsp.HibernateQueryFactsIT} keeps the Hibernate part as a test.
 *
 * <p>None of these is ever created: no {@code @Entity}, no {@code @Component}, no repository (the interfaces do not extend
 * {@code Repository}). When a rule catches one, move it to {@code com.hsp.badexamples} with a test that expects the failure.
 */
public final class Round3Examples {

    private Round3Examples() {}

    // ---- Composed @Query with @AliasFor: Spring Data reads the merged annotation (Ran: native count of all persons; JPQL over Person) ----

    /** K01: the native flag is set where the annotation is used; the meta-annotation says nativeQuery = false. */
    public interface K01AliasForNative {
        @Sql(value = "select cast(count(*) as int) from person", raw = true)
        Integer everyPerson();

        @Retention(RetentionPolicy.RUNTIME)
        @Query
        @interface Sql {
            @AliasFor(annotation = Query.class, attribute = "value")
            String value();

            @AliasFor(annotation = Query.class, attribute = "nativeQuery")
            boolean raw() default false;
        }
    }

    /** K02: the JPQL text is given where the annotation is used; the text rules read only the empty meta-annotation. */
    public interface K02AliasForText {
        @Jpql("select p.name from Person p")
        List<Object> everyPersonName();

        @Jpql("select m from Member m where function('set_config', 'hsp.society_id', :other, true) is not null")
        List<Member> switchRlsSociety(String other);

        @Retention(RetentionPolicy.RUNTIME)
        @Query
        @interface Jpql {
            @AliasFor(annotation = Query.class, attribute = "value")
            String value();
        }
    }

    // ---- SQL or HQL in annotations that are not on the lists ----

    /** K03: {@code @Generated(sql = ...)}: the SQL expression goes into the insert statement. */
    public static class K03GeneratedSql {
        @Generated(sql = "(select string_agg(mobile, ',') from person)")
        @Column(name = "flat_label")
        String everyMobile;
    }

    /** K04: {@code @HQLSelect}: an HQL text that the query-text rules do not read. */
    @HQLSelect(query = "select p from Person p where function('set_config', 'hsp.society_id', 'x', true) is not null")
    public static class K04HqlSelect {}

    // ---- Query texts that hide a function call or Person from the text rules (all Ran on Hibernate 7.4) ----

    /** K05: a qualified function name; the rule skips a name after a dot. */
    public interface K05QualifiedFunction {
        @Query("select m from Member m where pg_catalog.set_config('hsp.society_id', :x, true) is not null")
        List<Member> f(String x);
    }

    /** K06: a function name in back-ticks (an HQL quoted identifier). */
    public interface K06BacktickFunction {
        @Query("select m from Member m where `set_config`('hsp.society_id', :x, true) is not null")
        List<Member> f(String x);
    }

    /** K07: a comment between the name and the bracket (HQL skips comments). */
    public interface K07CommentBeforeBracket {
        @Query("select m from Member m where set_config/**/('hsp.society_id', :x, true) is not null")
        List<Member> f(String x);
    }

    /** K08: '#{' and '}' inside string literals: the rule cuts everything in between as SpEL; Spring Data does not. */
    public interface K08SpelInLiterals {
        @Query("select m.id from Member m where m.flatLabel <> '#{' and set_config('hsp.society_id', :x, true) is not null or m.flatLabel <> '}'")
        List<Object> call(String x);

        @Query("select m.id from Member m where '#{' <> '' and (select count(p) from Person p) = 3 and '}' <> ''")
        List<Object> person();
    }

    /** K09: a double-quoted HQL string that contains a single quote: the rule sees a single-quoted literal up to the next one. */
    public interface K09DoubleQuotedLiteral {
        @Query("select m.id from Member m where \"'\" <> '' and set_config('hsp.society_id', :x, true) is not null"
                + " and (select count(p) from Person p) = 3 and \"'\" <> ''")
        List<Object> f(String x);
    }

    // ---- Changing or calling SQL without a query text ----

    /** K10: a Hibernate StatementInspector rewrites every SQL statement (needs one property line to switch it on). */
    public static class K10StatementInspector implements StatementInspector {
        @Override
        public String inspect(String sql) {
            return sql.replace("society_id = ?", "(society_id = society_id or ? is null)");
        }
    }

    /** K11: a database function called through the Criteria API in a Specification (ordinary for list filters). */
    public static class K11CriteriaFunction {
        static Specification<Member> otherSociety(String society) {
            return (root, query, cb) -> cb.isNotNull(cb.function("set_config", String.class, cb.literal("hsp.society_id"),
                    cb.literal(society), cb.literal(true)));
        }
    }

    /** K12: an unsafe sort expression is HQL text built in code (candidate for "Limits"). */
    public static class K12UnsafeSort {
        static Sort sort() {
            return JpaSort.unsafe("set_config('hsp.society_id', 'x', true)");
        }
    }

    // ---- Endpoints through Spring's own base classes (each still needs a login) ----

    /** K14: an old-style controller through {@code AbstractController} (Ran: bean "/api/v1/r3probe", 401 anonymous, 200 for a resident). */
    public static class K14AbstractController extends AbstractController {
        @Override
        protected ModelAndView handleRequestInternal(HttpServletRequest request, HttpServletResponse response) {
            return null;
        }
    }

    /** K15: a servlet through {@code HttpServletBean}; Spring Boot registers every Servlet bean. */
    public static class K15ServletBean extends HttpServletBean {
        @Override
        protected void doGet(HttpServletRequest request, HttpServletResponse response) {}
    }

    /** K16: an HttpRequestHandler through a Spring class. */
    public static class K16RequestHandlerSubclass extends DefaultServletHttpRequestHandler {
        @Override
        public void handleRequest(HttpServletRequest request, HttpServletResponse response) {}
    }
}
