package com.hsp.badexamples;

import com.hsp.notification.store.NotificationStore;

/** F-010 (ADR-016): a feature that writes the outbox itself, past {@code NotificationService} and its checks. */
public class BadNotificationInternals {

    public int purge(NotificationStore store) {
        return store.purgeOld();
    }
}
