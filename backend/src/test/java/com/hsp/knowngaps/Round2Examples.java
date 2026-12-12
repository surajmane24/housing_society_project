package com.hsp.knowngaps;

import com.hsp.people.entity.Member;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.NamedStoredProcedureQuery;
import jakarta.persistence.OneToMany;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.JoinColumnOrFormula;
import org.hibernate.annotations.JoinFormula;
import org.hibernate.annotations.NamedNativeQuery;
import org.hibernate.annotations.SQLDeleteAll;
import org.hibernate.annotations.SQLOrder;
import org.hibernate.annotations.View;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryRewriter;
import org.springframework.data.jpa.repository.query.Procedure;
import org.springframework.web.HttpRequestHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.Controller;

/**
 * Security Tester, F-002 slice A fix round, round 2 (SEC-22 of {@code 05-security-report.md}): ordinary ways to write
 * direct SQL, a query over the people of all societies, or an endpoint without a permission rule, that the build rules of
 * {@code GuardRails} do not catch yet. {@link com.hsp.GuardRailKnownGapsTest} records each one as a known gap. G14 is in
 * {@code com.hsp.people.knowngaps}, because inside the people package the type rule does not help. (A {@code delete Person}
 * query is caught by {@code ArchitectureRulesTest.noBulkDeleteQueries}, so it is not listed.)
 *
 * <p>None of these is ever created: no {@code @Entity}, no {@code @Component}, the repository interfaces are
 * {@code @NoRepositoryBean} or plain interfaces, the servlet is not registered. When a rule catches one, move it to
 * {@code com.hsp.badexamples} with a test that expects the failure.
 */
public final class Round2Examples {

    private Round2Examples() {}

    // ---- SQL in annotations that are not on the list (the listed ones are only found as direct annotations) ----

    /** Two Hibernate named native queries: the compiler wraps them in {@code @NamedNativeQueries}, which is not listed. */
    @NamedNativeQuery(name = "G01.a", query = "select * from person")
    @NamedNativeQuery(name = "G01.b", query = "select * from society_member")
    public static class G01HibernateNamedNativeQueries {}

    /** {@code @JoinFormula} is listed, but here it sits inside {@code @JoinColumnOrFormula}. */
    public static class G02JoinColumnOrFormula {
        @ManyToOne
        @JoinColumnOrFormula(formula = @JoinFormula(value = "(select m.id from society_member m limit 1)", referencedColumnName = "id"))
        Member anyMember;
    }

    /** {@code @SQLDeleteAll}: SQL text, not listed. */
    public static class G03SqlDeleteAll {
        @OneToMany
        @SQLDeleteAll(sql = "delete from society_member")
        List<Member> members;
    }

    /** {@code @View} (Hibernate 7): the entity is a SQL query. */
    @View(query = "select id, society_id from society_member")
    public static class G04View {}

    /** {@code @Filter} and {@code @FilterDef}: SQL conditions, auto-enabled. */
    @FilterDef(name = "g05", defaultCondition = "1=1", autoEnabled = true)
    @Filter(name = "g05", condition = "1=1 or society_id is not null")
    public static class G05Filter {}

    /** {@code @SQLOrder}: SQL text. */
    public static class G06SqlOrder {
        @OneToMany
        @SQLOrder("(select count(*) from person)")
        List<Member> members;
    }

    /** Stored procedures through Spring Data {@code @Procedure}. */
    public interface G07Procedure {
        @Procedure(procedureName = "set_config")
        String setConfig(String name, String value, boolean local);
    }

    /** Stored procedures through {@code @NamedStoredProcedureQuery}. */
    @NamedStoredProcedureQuery(name = "G08.any", procedureName = "pg_terminate_backend")
    public static class G08NamedStoredProcedure {}

    /**
     * A native query through a composed annotation: Spring Data reads {@code @Query} with {@code findMergedAnnotation},
     * the rule only looks for {@code @Query(nativeQuery = true)} directly on the method. The annotation type is declared
     * outside this class on purpose (as if it came from a shared module).
     */
    public interface G09ComposedNativeQuery {
        @ComposedNative
        List<Member> everyMemberOfEverySociety();
    }

    // ---- Queries over Person or Society that the text rule does not see ----

    /** A rewriter turns an innocent query into one over Person when it runs. */
    public interface G11QueryRewriter {
        class Rewrite implements QueryRewriter {
            @Override
            public String rewrite(String query, Sort sort) {
                return "select p from Pers" + "on p";
            }
        }

        @Query(value = "select m from Member m", queryRewriter = Rewrite.class)
        List<Object> innocent();
    }

    /** A query over the shared superclass (implicit polymorphism) does not name Person. Not run: Hibernate 7 may refuse it. */
    public interface G12ImplicitPolymorphism {
        @Query("select a from com.hsp.common.entity.AuditedEntity a")
        List<Object> everyAuditedRow();
    }

    /** A SQL function inside JPQL: after F-024 this would set the society of row-level security. */
    public interface G13HqlFunction {
        @Query("select m from Member m where function('set_config', 'hsp.society_id', :other, true) is not null")
        List<Member> switchRlsSociety(String other);
    }


    /** {@code @NamedQuery} on an entity: the rule reads only {@code @Query} on methods. */
    @NamedQuery(name = "G21.everyone", query = "select p from Person p")
    public static class G21NamedQueryOnEntity {}


    /** A comma without a space before the entity name. */
    public interface G28CommaWithoutSpace {
        @Query("select p from Member m,Person p")
        List<Object> everyone();
    }

    /** {@code insert into Society}: neither from, join, update nor a comma. */
    public interface G31InsertInto {
        @Modifying
        @Query("insert into Society (id, name) select m.id, 'copy' from Member m")
        int copy();
    }

    // ---- Endpoints without a permission rule (each still needs a login, because everything else is closed) ----

    /** A servlet. */
    @WebServlet("/api/v1/servlet")
    public static class G15Servlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest req, HttpServletResponse resp) {}
    }

    /** An old-style controller; with a bean name that starts with "/" it is an endpoint. */
    public static class G16LegacyController implements Controller {
        @Override
        public ModelAndView handleRequest(HttpServletRequest request, HttpServletResponse response) {
            return null;
        }
    }

    /** An {@code HttpRequestHandler}; the same. */
    public static class G17HttpRequestHandler implements HttpRequestHandler {
        @Override
        public void handleRequest(HttpServletRequest request, HttpServletResponse response) {}
    }
}

/** The composed annotation of G09, declared in another top-level type. */
@Retention(RetentionPolicy.RUNTIME)
@Query(value = "select * from society_member", nativeQuery = true)
@interface ComposedNative {}
