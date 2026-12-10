package com.hsp.common.error;

import java.util.List;

/** Request data is invalid; carries one violation per field. */
public class ValidationFailedException extends HspException {

    public ValidationFailedException(String logMessage, List<FieldViolation> violations) {
        super(ErrorCode.VALIDATION_FAILED, logMessage, violations, violations.size());
    }
}
