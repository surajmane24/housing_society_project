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
 * Put on a list endpoint that takes a {@link PageQuery}: the OpenAPI contract then shows the three query parameters
 * {@code page}, {@code size} and {@code sort} (instead of one object), so the generated client sends them right.
 * Use it together with {@code @Parameter(hidden = true)} on the {@code PageQuery} argument.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@Operation(parameters = {
        @Parameter(name = "page", in = ParameterIn.QUERY, description = "Page number, starting at 0",
                schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0")),
        @Parameter(name = "size", in = ParameterIn.QUERY, description = "Page size, 1 to 100",
                schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100", defaultValue = "20")),
        @Parameter(name = "sort", in = ParameterIn.QUERY, description = "field,asc or field,desc; repeatable",
                array = @ArraySchema(schema = @Schema(type = "string")))})
public @interface PagingParameters {}
