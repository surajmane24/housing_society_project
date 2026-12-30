package com.hsp.common.ops;

/** How a warning leaves the server. The mail part of HSP implements it; the warnings know nothing of mail. */
public interface OperatorMail {

    enum Result { ACCEPTED, TRY_AGAIN, NOT_SENT }

    /** Takes one of the 20 places a day for warnings, never one of another kind of mail. False: all are used. */
    boolean takePlace();

    /** One try. Never throws and logs nothing. */
    Result send(String to, String subject, String text);
}
