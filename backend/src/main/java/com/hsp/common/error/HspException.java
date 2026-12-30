package com.hsp.common.error;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Base of every expected application error. The {@link GlobalExceptionHandler} turns it into problem+json with the
 * code's HTTP status. The Java message is for logs only; the client text comes from the message bundle.
 */
public class HspException extends RuntimeException {

    private final ErrorCode code;
    private final transient List<FieldViolation> violations;
    private final transient Object[] detailArgs;
    private final transient Map<String, Object> properties = new LinkedHashMap<>();
    private String detailKey;
    private transient Runnable afterRollback;

    public HspException(ErrorCode code, String logMessage) {
        this(code, logMessage, List.of());
    }

    public HspException(ErrorCode code, String logMessage, List<FieldViolation> violations, Object... detailArgs) {
        super(logMessage);
        this.code = code;
        this.violations = violations == null ? List.of() : List.copyOf(violations);
        this.detailArgs = detailArgs;
    }

    /** Adds a machine-readable property to the problem body, e.g. {@code triesLeft} or {@code retryAfterSeconds}. */
    public HspException with(String name, Object value) {
        properties.put(name, value);
        return this;
    }

    /** Another text than the default of the code, as a message key: one code can be the answer in more than one place (F-007: too many uploads). */
    public HspException withDetail(String messageKey) {
        this.detailKey = messageKey;
        return this;
    }

    /**
     * For an error that has to leave a record although the transaction of the request was rolled back (F-025: a limit was reached). The {@link
     * GlobalExceptionHandler} calls it once, when that transaction has ended.
     */
    public HspException recordAfterRollback(Runnable record) {
        Runnable before = afterRollback;
        afterRollback = before == null ? record : () -> {
            before.run();
            record.run();
        };
        return this;
    }

    protected void afterRollback() {
        if (afterRollback != null) {
            afterRollback.run();
        }
    }

    /** The message key of the text, or null for the default of the code. */
    public String detailKey() {
        return detailKey;
    }

    public Map<String, Object> properties() {
        return Map.copyOf(properties);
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
