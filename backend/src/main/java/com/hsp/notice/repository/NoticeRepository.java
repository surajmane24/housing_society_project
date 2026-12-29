package com.hsp.notice.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.entity.NoticeCategory;
import com.hsp.notice.entity.NoticeStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** The notices of the society of the request. Every filter parameter is always given: no filter is every value, and {@code %} for the search. */
@Transactional(readOnly = true)
public interface NoticeRepository extends HspRepository<Notice, UUID> {

    /**
     * "Live" in a query, with {@code :today} = the day in India at this request; the twin of {@link Notice#stateOn} (design D-5). Never NULL,
     * so {@code not (LIVE)} may be written.
     */
    String LIVE = "(n.status = com.hsp.notice.entity.NoticeStatus.PUBLISHED and (n.showUntil is null or n.showUntil >= :today))";

    /** The category and the search in title and text (AC-7.2, AC-8.6); the pattern comes from {@code SearchText.contains}. */
    String FILTER = " n.category in :categories and (lower(n.title) like :search escape '\\' or lower(n.body) like :search escape '\\')";

    /** The state filter of the committee's list: the stored statuses, and for the published ones whether live and expired ones are wanted. */
    String STATE = " n.status in :statuses and (n.status <> com.hsp.notice.entity.NoticeStatus.PUBLISHED or (:live = true and " + LIVE + ") or (:expired = true and not " + LIVE + "))";

    /** The feed (AC-8.1, 8.3): live notices only, whoever asks; {@code r} is the caller's own read receipt. */
    String FEED = " from Notice n left join NoticeRead r on r.noticeId = n.id and r.memberId = :me where " + LIVE + " and" + FILTER + " and (:unreadOnly = false or r.id is null)";

    /** @param readId null while the person has not opened the notice */
    record FeedRow(Notice notice, UUID readId) {}

    Optional<Notice> findByRequestKey(UUID requestKey);

    /** AC-7.1, 7.4: by the time of publishing; a draft by its last change. */
    @Query(value = "select n from Notice n where" + STATE + " and" + FILTER
            + " order by case when :oldestFirst = true then coalesce(n.publishedAt, n.updatedAt) end asc, coalesce(n.publishedAt, n.updatedAt) desc, n.id",
            countQuery = "select count(n) from Notice n where" + STATE + " and" + FILTER)
    Page<Notice> findAll(@Param("statuses") Collection<NoticeStatus> statuses, @Param("live") boolean live, @Param("expired") boolean expired, @Param("today") LocalDate today,
            @Param("categories") Collection<NoticeCategory> categories, @Param("search") String search, @Param("oldestFirst") boolean oldestFirst, Pageable page);

    /** BR-11: a pin counts only while the notice is live. */
    @Query("select count(n) from Notice n where n.pinnedAt is not null and " + LIVE)
    long countPinned(@Param("today") LocalDate today);

    /** BR-9, B-067: when the newest Urgent or the newest normal notices were published, the newest first; withdrawn and expired ones too. */
    @Query("select n.publishedAt from Notice n where n.urgent = :urgent and n.publishedAt > :since order by n.publishedAt desc, n.id")
    List<Instant> publishedAfter(@Param("urgent") boolean urgent, @Param("since") Instant since, Limit limit);

    @Query(value = "select new com.hsp.notice.repository.NoticeRepository$FeedRow(n, r.id)" + FEED
            + " order by case when n.pinnedAt is null then 1 else 0 end, n.pinnedAt desc, n.publishedAt desc, n.id", countQuery = "select count(n)" + FEED)
    Page<FeedRow> feed(@Param("me") UUID me, @Param("today") LocalDate today, @Param("categories") Collection<NoticeCategory> categories, @Param("search") String search,
            @Param("unreadOnly") boolean unreadOnly, Pageable page);
}
