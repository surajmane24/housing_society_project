package com.hsp.notice.service;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.text.SearchText;
import com.hsp.common.time.BusinessTime;
import com.hsp.notice.dto.NoticeListItem;
import com.hsp.notice.entity.NoticeCategory;
import com.hsp.notice.entity.NoticeState;
import com.hsp.notice.entity.NoticeStatus;
import com.hsp.notice.repository.NoticeRepository;
import java.time.Clock;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What is read of notices the committee's list of all notices (N3). */
@Service
@Transactional(readOnly = true)
public class NoticeQueryService {

    private final NoticeRepository notices;
    private final NoticeViews views;
    private final Clock clock;

    NoticeQueryService(NoticeRepository notices, NoticeViews views,
            Clock clock) {
        this.notices = notices;
        this.views = views;
        this.clock = clock;
    }

    /**
     * US-7.
     *
     * @param state absent = all
     * @param q     2 to 100 characters in title or text, in any case; blank = absent
     */
    public PageResponse<NoticeListItem> all(NoticeState state, NoticeCategory category, String q, PageQuery page) {
        Set<NoticeStatus> statuses = state == null ? EnumSet.allOf(NoticeStatus.class) : EnumSet.of(switch (state) {
            case DRAFT -> NoticeStatus.DRAFT;
            case PUBLISHED, EXPIRED -> NoticeStatus.PUBLISHED;
            case WITHDRAWN -> NoticeStatus.WITHDRAWN;
        });
        Sort.Order asked = page.sort().getOrderFor("publishedAt");
        return PageResponse.of(notices.findAll(statuses, state != NoticeState.EXPIRED, state != NoticeState.PUBLISHED, BusinessTime.today(clock), categories(category), pattern(q),
                asked != null && asked.isAscending(), PageRequest.of(page.page(), page.size())), views::listItem);
    }

    private static Set<NoticeCategory> categories(NoticeCategory category) {
        return category == null ? EnumSet.allOf(NoticeCategory.class) : EnumSet.of(category);
    }

    /** {@code %}, {@code _} and {@code \} of the person are letters like any other. */
    private static String pattern(String q) {
        String text = NoticeRules.requireSearch(q);
        return text == null ? "%" : SearchText.contains(text);
    }
}
