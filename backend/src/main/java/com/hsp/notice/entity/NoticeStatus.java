package com.hsp.notice.entity;

/** The stored status of a notice. "Expired" is not stored, it follows the last day at each request: {@link NoticeState}. */
public enum NoticeStatus {
    DRAFT,
    PUBLISHED,
    /** Taken back by the committee; final (BR-6). */
    WITHDRAWN
}
