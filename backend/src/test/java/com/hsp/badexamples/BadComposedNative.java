package com.hsp.badexamples;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import org.springframework.data.jpa.repository.Query;

/** The composed annotation of {@link BadComposedNativeQuery}. */
@Retention(RetentionPolicy.RUNTIME)
@Query(value = "select * from society_member", nativeQuery = true)
public @interface BadComposedNative {}
