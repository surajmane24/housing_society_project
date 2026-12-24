package com.hsp.notice.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notice.entity.NoticeRead;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The read receipts of the society of the request. */
@Transactional(readOnly = true)
public interface NoticeReadRepository extends HspRepository<NoticeRead, UUID> {

    Optional<NoticeRead> findByNoticeIdAndMemberId(UUID noticeId, UUID memberId);
}
