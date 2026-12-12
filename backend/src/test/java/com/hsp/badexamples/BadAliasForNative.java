package com.hsp.badexamples;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import org.springframework.core.annotation.AliasFor;
import org.springframework.data.jpa.repository.Query;

/** SEC-24 K01: the native flag is set where the composed annotation is used; the meta-annotation says nativeQuery = false. */
public interface BadAliasForNative {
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
