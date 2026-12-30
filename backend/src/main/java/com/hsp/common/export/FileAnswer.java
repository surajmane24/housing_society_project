package com.hsp.common.export;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Put on an address that answers with an Excel file or a PDF, so that the contract says so. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@ApiResponse(responseCode = "200", content = {
        @Content(mediaType = ExportFormat.XLSX_TYPE, schema = @Schema(type = "string", format = "binary")),
        @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary"))})
public @interface FileAnswer {}
