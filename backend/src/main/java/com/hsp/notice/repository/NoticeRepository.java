package com.hsp.notice.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notice.entity.Notice;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** The notices of the society of the request. */
@Transactional(readOnly = true)
public interface NoticeRepository extends HspRepository<Notice, UUID> {

    /**
     * "Live" in a query, with {@code :today} = the day in India at this request; the twin of {@link Notice#stateOn} (design D-5). Never NULL,
     * so {@code not (LIVE)} may be written.
     */
    String LIVE = "(n.status = com.hsp.notice.entity.NoticeStatus.PUBLISHED and (n.showUntil is null or n.showUntil >= :today))";

    Optional<Notice> findByRequestKey(UUID requestKey);

    /** BR-11: a pin counts only while the notice is live. */
    @Query("select count(n) from Notice n where n.pinnedAt is not null and " + LIVE)
    long countPinned(@Param("today") LocalDate today);
}
