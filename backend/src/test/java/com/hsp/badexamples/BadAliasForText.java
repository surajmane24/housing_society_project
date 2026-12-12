package com.hsp.badexamples;

import com.hsp.people.entity.Member;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import org.springframework.core.annotation.AliasFor;
import org.springframework.data.jpa.repository.Query;

/** SEC-24 K02: the JPQL text is given where the composed annotation is used; the text rules used to read only the empty meta-annotation. */
public interface BadAliasForText {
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
