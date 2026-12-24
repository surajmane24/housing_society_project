package com.hsp.notice.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notice.entity.NoticeRead;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** The read receipts of the society of the request. */
@Transactional(readOnly = true)
public interface NoticeReadRepository extends HspRepository<NoticeRead, UUID> {

    Optional<NoticeRead> findByNoticeIdAndMemberId(UUID noticeId, UUID memberId);

    /** Only the time, without the entity: the receipt is loaded under its lock when it has to be written. */
    @Query("select r.lastReadAt from NoticeRead r where r.noticeId = :notice and r.memberId = :member")
    Optional<Instant> lastReadAt(@Param("notice") UUID noticeId, @Param("member") UUID memberId);
}
