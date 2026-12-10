package com.hsp.common.paging;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Put on a {@link PageQuery} controller parameter to list the entity properties a client may sort by.
 * Any other sort field gives 400 VALIDATION_FAILED (no silent ignoring).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface SortableFields {
    String[] value();
}
