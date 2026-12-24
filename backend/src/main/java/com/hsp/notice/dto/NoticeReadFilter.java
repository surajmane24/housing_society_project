package com.hsp.notice.dto;

/** Which rows of the read receipts are wanted (AC-11.2). */
public enum NoticeReadFilter {
    ALL,
    /** Also those who read it only before the last update. */
    READ,
    NOT_READ,
    READ_BEFORE_UPDATE
}
