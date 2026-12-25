package com.hsp.notice.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.notice.dto.NoticeListItem;
import com.hsp.notice.entity.NoticeCategory;
import com.hsp.notice.entity.NoticeState;
import com.hsp.notice.service.NoticeQueryService;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The committee's list of the notices of every status (F-008 N3). */
@RestController
@Validated
@RequestMapping("/api/v1/all-notices")
public class AllNoticesController {

    private final NoticeQueryService queries;

    public AllNoticesController(NoticeQueryService queries) {
        this.queries = queries;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    @PagingParameters
    public PageResponse<NoticeListItem> list(@RequestParam(required = false) NoticeState status, @RequestParam(required = false) NoticeCategory category,
            @RequestParam(required = false) String q, @Parameter(hidden = true) @SortableFields("publishedAt") PageQuery page) {
        return queries.all(CurrentUser.require(), status, category, q, page);
    }
}
