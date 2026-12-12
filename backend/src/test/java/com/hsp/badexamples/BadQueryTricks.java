package com.hsp.badexamples;

import com.hsp.people.entity.Member;
import java.util.List;
import org.springframework.data.jpa.repository.Query;

/** SEC-24 K05 to K09: query texts that hid a function call or Person from the text rules (all ran on Hibernate 7.4). */
public interface BadQueryTricks {
    /** K05: a qualified function name. */
    @Query("select m from Member m where pg_catalog.set_config('hsp.society_id', :x, true) is not null")
    List<Member> qualified(String x);

    /** K06: a function name in back-ticks (an HQL quoted identifier). */
    @Query("select m from Member m where `set_config`('hsp.society_id', :x, true) is not null")
    List<Member> backticks(String x);

    /** K07: a comment between the name and the bracket. */
    @Query("select m from Member m where set_config/**/('hsp.society_id', :x, true) is not null")
    List<Member> comment(String x);

    /** K08: '#{' and '}' inside string literals. */
    @Query("select m.id from Member m where m.flatLabel <> '#{' and set_config('hsp.society_id', :x, true) is not null or m.flatLabel <> '}'")
    List<Object> spelCallInLiterals(String x);

    /** K08: the same trick to hide a query from Person. */
    @Query("select m.id from Member m where '#{' <> '' and (select count(p) from Person p) = 3 and '}' <> ''")
    List<Object> spelPersonInLiterals();

    /** K09: a double-quoted HQL string that contains a single quote. */
    @Query("select m.id from Member m where \"'\" <> '' and set_config('hsp.society_id', :x, true) is not null"
            + " and (select count(p) from Person p) = 3 and \"'\" <> ''")
    List<Object> doubleQuoted(String x);

    /** A double-quoted function name in front of a bracket. */
    @Query("select m from Member m where \"set_config\"('hsp.society_id', :x, true) is not null")
    List<Member> doubleQuotedName(String x);

    /** SpEL that is not a parameter and not the entity name: it would write query text. */
    @Query("select m from Member m where #{'1 = 1'}")
    List<Member> spelText();
}
