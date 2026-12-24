package com.hsp.notice.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.notice.dto.NoticeReadFilter;
import com.hsp.notice.dto.NoticeReadRow;
import com.hsp.notice.dto.NoticeReadSummary;
import com.hsp.notice.service.NoticeReadService;
import io.swagger.v3.oas.annotations.Parameter;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The read receipts of a notice (F-008 N15, N16): the only two addresses, with the list of all notices, that say anything about other readers. */
@RestController
@Validated
@RequestMapping("/api/v1/notices/{id}/reads")
public class NoticeReadController {

    private final NoticeReadService reads;

    public NoticeReadController(NoticeReadService reads) {
        this.reads = reads;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('NOTICE_READS_VIEW')")
    public NoticeReadSummary readReceiptSummary(@PathVariable UUID id) {
        return reads.summary(CurrentUser.require(), id);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('NOTICE_READS_VIEW')")
    @PagingParameters
    public PageResponse<NoticeReadRow> readReceipts(@PathVariable UUID id, @RequestParam(defaultValue = "ALL") NoticeReadFilter show, @RequestParam(required = false) String q,
            @Parameter(hidden = true) @SortableFields({}) PageQuery page) {
        return reads.list(CurrentUser.require(), id, show, q, page);
    }
}
