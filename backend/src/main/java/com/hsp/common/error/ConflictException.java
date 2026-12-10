package com.hsp.common.error;


/** The request conflicts with the current state, for example a duplicate business key. */
public class ConflictException extends HspException {

    public ConflictException(String logMessage) {
        super(ErrorCode.CONFLICT, logMessage);
    }
}
