package com.hsp.common.error;


/** The caller is authenticated but not allowed to do this. */
public class ForbiddenException extends HspException {

    public ForbiddenException(String logMessage) {
        super(ErrorCode.FORBIDDEN, logMessage);
    }
}
