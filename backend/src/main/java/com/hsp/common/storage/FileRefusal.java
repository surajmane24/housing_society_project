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
        /** a picture whose decoding ended at the time limit of the server (B-084); {@code UploadTries} counts it (B-004) */
        TOOK_TOO_LONG,
        /** a picture with more pixels than allowed */
        TOO_MANY_PIXELS,
        /** the virus check found something in a PDF (B-065) */
        VIRUS
    }

    private final Reason reason;

    public FileRefusal(Reason reason) {
        super(ErrorCode.FILE_REFUSED, "File refused: " + reason);
        this.reason = reason;
        with("reason", reason.name());
        switch (reason) {
            case VIRUS -> withDetail("error.FILE_REFUSED.virus");
            case TOOK_TOO_LONG -> withDetail("error.FILE_REFUSED.tookTooLong");
            default -> { }
        }
    }

    /** Names only the kinds this place accepts: a complaint takes photos and no PDF (B-072). A reason with a text of its own keeps it. */
    FileRefusal at(FilePolicy policy) {
        if (!policy.kinds().contains(FileKind.PDF) && reason != Reason.VIRUS && reason != Reason.TOOK_TOO_LONG) {
            withDetail("error.FILE_REFUSED.photoOnly");
        }
        return this;
    }

    public Reason reason() {
        return reason;
    }
}
