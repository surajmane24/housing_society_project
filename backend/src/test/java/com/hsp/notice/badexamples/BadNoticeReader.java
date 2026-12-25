package com.hsp.notice.badexamples;

import com.hsp.common.security.Role;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.entity.NoticeStatus;
import java.util.Set;

/** F-008 (C-1): a class that decides itself who sees a notice, by its status and by the name of a role. {@code NoticeVisibility} does that. */
public class BadNoticeReader {

    public boolean sees(Notice notice, Set<Role> roles) {
        return notice.getStatus() == NoticeStatus.PUBLISHED || roles.contains(Role.COMMITTEE_MEMBER);
    }
}
