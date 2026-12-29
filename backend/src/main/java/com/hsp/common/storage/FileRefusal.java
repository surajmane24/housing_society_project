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
        TOO_MANY_PIXELS,
        /** the virus check found something in a PDF (B-065) */
        VIRUS
    }

    private final Reason reason;
    private final boolean timeLimit;

    public FileRefusal(Reason reason) {
        this(reason, false);
    }

    private FileRefusal(Reason reason, boolean timeLimit) {
        super(ErrorCode.FILE_REFUSED, "File refused: " + reason + (timeLimit ? " (time limit)" : ""));
        this.reason = reason;
        this.timeLimit = timeLimit;
        with("reason", reason.name());
        if (reason == Reason.VIRUS) {
            withDetail("error.FILE_REFUSED.virus");
        }
    }

    /** A picture whose decoding ended at the time limit of the server. The person is told {@code UNREADABLE}; {@code UploadTries} counts it (B-004). */
    public static FileRefusal atTheTimeLimit() {
        return new FileRefusal(Reason.UNREADABLE, true);
    }

    public Reason reason() {
        return reason;
    }

    public boolean endedAtTheTimeLimit() {
        return timeLimit;
    }
}
