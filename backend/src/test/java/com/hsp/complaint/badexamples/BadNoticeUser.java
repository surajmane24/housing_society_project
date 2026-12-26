package com.hsp.complaint.badexamples;

import com.hsp.notice.service.NoticeLock;

/** F-009 (C-7): the complaint module takes the lock of another module. It has its own two. */
public class BadNoticeUser {

    public void write(NoticeLock lock) {
        lock.acquire();
    }
}
