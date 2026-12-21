package com.hsp.notification.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notification.entity.InboxItem;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Inbox items. Every query of a person's inbox filters by the person (design 5.10). */
@Transactional(readOnly = true)
public interface InboxItemRepository extends HspRepository<InboxItem, UUID> {
}
