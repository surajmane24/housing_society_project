package com.hsp.notice.dto;

/** Why a person can read the notices: by a flat, as a resident, or by a role in the committee (AC-11.2). */
public enum NoticeReaderRelation {
    OWNER,
    TENANT,
    FAMILY_MEMBER,
    COMMITTEE
}
