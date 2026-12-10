package com.hsp.common.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a handler method that needs no login (BR-14). Every other handler method must carry
 * {@code @PreAuthorize} (AC-3.6, checked by the build). The paths are also listed in {@code PublicApi}; a test
 * compares both lists.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface PublicEndpoint {}
