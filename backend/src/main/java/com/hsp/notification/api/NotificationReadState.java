package com.hsp.notification.api;

import java.util.UUID;

/** For read receipts (F-008, design 5.10): how many Inbox items of one Source are read and unread. Counts only, no names or texts. */
public interface NotificationReadState {

    record ReadCounts(long read, long unread) {}

    /** Needs the society of the caller (its transaction or a read transaction). */
    ReadCounts counts(Source source);
}
