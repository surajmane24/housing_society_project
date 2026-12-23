package com.hsp.common.storage;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;

/** The content of an uploaded file is not accepted: 422 {@code FILE_REFUSED} with the property {@code reason}, so the person reads why (AC-2.2). */
public class FileRefusal extends HspException {

    public enum Reason {
        /** no bytes at all */
        EMPTY,
        /** the content is none of the kinds the feature accepts */
        TYPE,
        /** the content starts right but cannot be read (damaged, cut off, or a colour model the server does not know) */
        UNREADABLE,
        /** a picture with more pixels than allowed */
        TOO_MANY_PIXELS
    }

    private final Reason reason;

    public FileRefusal(Reason reason) {
        super(ErrorCode.FILE_REFUSED, "File refused: " + reason);
        this.reason = reason;
        with("reason", reason.name());
    }

    public Reason reason() {
        return reason;
    }
}
