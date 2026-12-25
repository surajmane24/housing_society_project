package com.hsp.notice.entity;

/** What the committee sees as the status of a notice on a day (F-008 design D-5). Only {@link #PUBLISHED} is live. */
public enum NoticeState {
    DRAFT,
    PUBLISHED,
    /** Published, and the last day ("Show until") is over in India. */
    EXPIRED,
    WITHDRAWN
}
