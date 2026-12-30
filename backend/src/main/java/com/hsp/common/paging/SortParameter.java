package com.hsp.common.paging;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Put on the export of a list, whose {@link PageQuery} is taken for its order only: the contract then shows {@code sort} and no page, because a file holds every
 * match (F-012 design 3.4). A {@code page} in the address changes nothing.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@Operation(description = "Every match, not one page: page and size are ignored.", parameters = @Parameter(name = "sort", in = ParameterIn.QUERY, description = "field,asc or field,desc; as in the list",
        array = @ArraySchema(schema = @Schema(type = "string"))))
public @interface SortParameter {}
