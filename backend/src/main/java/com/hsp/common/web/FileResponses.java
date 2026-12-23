package com.hsp.common.web;

import java.nio.charset.StandardCharsets;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * The answer for a file the person asked for: a download, never shown inline, never kept by a cache (F-005 AC-13.1). If a browser opens it
 * as a page anyway, the policy lets it load and run nothing, and no other site can embed it (F-007 design 1, AC-2.6).
 */
public final class FileResponses {

    private FileResponses() {}

    /** {@code fileName} must be made of letters, digits, dash, underscore and dot; anything else becomes an underscore. */
    public static ResponseEntity<byte[]> attachment(byte[] content, String fileName, MediaType type) {
        String safe = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        return ResponseEntity.ok()
                .contentType(type)
                .contentLength(content.length)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(safe, StandardCharsets.UTF_8).build().toString())
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header("Cross-Origin-Resource-Policy", "same-site")
                .body(content);
    }

    public static ResponseEntity<byte[]> pdf(byte[] content, String fileName) {
        return attachment(content, fileName, MediaType.APPLICATION_PDF);
    }
}
