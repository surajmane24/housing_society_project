package com.hsp.common.error;

import java.util.List;

/**
 * Base of every expected application error. The {@link GlobalExceptionHandler} turns it into problem+json with the
 * code's HTTP status. The Java message is for logs only; the client text comes from the message bundle.
 */
public class HspException extends RuntimeException {

    private final ErrorCode code;
    private final transient List<FieldViolation> violations;
    private final transient Object[] detailArgs;

    public HspException(ErrorCode code, String logMessage) {
        this(code, logMessage, List.of());
    }

    public HspException(ErrorCode code, String logMessage, List<FieldViolation> violations, Object... detailArgs) {
        super(logMessage);
        this.code = code;
        this.violations = violations == null ? List.of() : List.copyOf(violations);
        this.detailArgs = detailArgs;
    }

    public ErrorCode code() {
        return code;
    }

    public List<FieldViolation> violations() {
        return violations;
    }

    public Object[] detailArgs() {
        return detailArgs;
    }
}
