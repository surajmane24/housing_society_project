package com.hsp.notification.api;

import java.util.Set;
import java.util.UUID;

/**
 * SPI (recipe 2.3 step 5, AC-4.6): the owning feature says whether the Source of an Inbox item can still be opened by this member
 * (a cancelled bill, a reversed payment, a flat he no longer may see: not available). The inbox shows "Open" only when it is.
 * A Source kind without an access bean is never available. Runs in a read transaction bound to the society.
 */
public interface NotificationSourceAccess {

    /** The Source kinds this bean answers for ({@link SourceKinds}). */
    Set<String> sourceKinds();

    boolean available(UUID memberId, Source source);
}
