package com.hsp.common.error;

import org.springframework.http.HttpStatus;

/** Stable, machine-readable error codes (AC-5.1). Clients switch on {@code code}, never on the text. */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    BAD_REQUEST(HttpStatus.BAD_REQUEST),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    CONFLICT(HttpStatus.CONFLICT),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT),
    /** A programming error: tenant data was touched without a society context. Logged, never the client's fault. */
    SOCIETY_CONTEXT_MISSING(HttpStatus.INTERNAL_SERVER_ERROR),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    /** {@code urn:hsp:problem:validation-failed} */
    public String type() {
        return "urn:hsp:problem:" + name().toLowerCase().replace('_', '-');
    }

    public String titleKey() {
        return "error." + name() + ".title";
    }

    public String detailKey() {
        return "error." + name() + ".detail";
    }
}
