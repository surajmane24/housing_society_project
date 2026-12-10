package com.hsp.common.error;


/** A requested record does not exist (or belongs to another society). */
public class NotFoundException extends HspException {

    public NotFoundException(String logMessage) {
        super(ErrorCode.NOT_FOUND, logMessage);
    }
}
