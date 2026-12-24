package com.hsp.notification.api;

import java.util.UUID;

/** The read state of the Inbox items of one Source, for the feature that owns the Source (F-008). Counts only, no names or texts. */
public interface NotificationReadState {

    record ReadCounts(long read, long unread) {}

    /** Needs the society of the caller (its transaction or a read transaction). */
    ReadCounts counts(Source source);

    /**
     * The person opened the Source itself, not through the inbox: his unread Inbox items about it become Read, so a push that is still held is not
     * sent (AC-10.3). Nobody else's items change; items that are Read keep their time. In the caller's transaction, if there is one.
     *
     * @param memberId the person who opened it: always the caller of the request, never an id from the request
     * @return how many items became Read
     */
    int markRead(UUID memberId, Source source);
}
