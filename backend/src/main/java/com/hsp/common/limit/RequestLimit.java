package com.hsp.common.limit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * How often this address may be called (B-004). On a controller method that has a permission: the call is counted after the permission check and before the work,
 * so a person without the permission uses no place. The one too many is 429 {@code RATE_LIMITED}. The figures are settings, see {@link RequestLimits}.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequestLimit {

    LimitedRequest value();
}
