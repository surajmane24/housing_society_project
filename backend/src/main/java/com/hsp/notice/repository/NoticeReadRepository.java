package com.hsp.notice.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notice.entity.NoticeRead;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** The read receipts of the society of the request. */
@Transactional(readOnly = true)
public interface NoticeReadRepository extends HspRepository<NoticeRead, UUID> {

    Optional<NoticeRead> findByNoticeIdAndMemberId(UUID noticeId, UUID memberId);

    /** Only the content version that was shown, without the entity: the receipt is loaded under its lock when it has to be written. */
    @Query("select r.contentVersion from NoticeRead r where r.noticeId = :notice and r.memberId = :member")
    Optional<Long> shownVersion(@Param("notice") UUID noticeId, @Param("member") UUID memberId);

    /**
     * One receipt, without the entity.
     *
     * @param contentVersion the content version the person was shown last
     */
    record Receipt(UUID memberId, Instant firstReadAt, long contentVersion) {

        /** Not the person (AC-11.10). */
        @Override
        public String toString() {
            return "Receipt[]";
        }
    }

    /** Every receipt of a notice, also of people who are no readers any more: the caller keeps the readers (AC-11.5). */
    @Query("select new com.hsp.notice.repository.NoticeReadRepository$Receipt(r.memberId, r.firstReadAt, r.contentVersion) from NoticeRead r where r.noticeId = :notice")
    List<Receipt> receipts(@Param("notice") UUID noticeId);

    record ReadCount(UUID noticeId, long read) {}

    /** How many of these people have read each of these notices; a notice that nobody read is absent. */
    @Query("select new com.hsp.notice.repository.NoticeReadRepository$ReadCount(r.noticeId, count(r)) from NoticeRead r where r.noticeId in :notices and r.memberId in :members group by r.noticeId")
    List<ReadCount> counts(@Param("notices") Collection<UUID> noticeIds, @Param("members") Collection<UUID> memberIds);
}
