package com.hsp.complaint.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.HandlerComplaintListItem;
import com.hsp.complaint.dto.HandlerComplaintView;
import com.hsp.complaint.dto.HandlerPerson;
import com.hsp.complaint.service.ComplaintQueryService;
import io.swagger.v3.oas.annotations.Parameter;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** All complaints of the society, for handlers (F-009 design 3.1). There is no export (AC-6.10). */
@RestController
@RequestMapping("/api/v1/complaints")
public class ComplaintController {

    private final ComplaintQueryService queries;

    public ComplaintController(ComplaintQueryService queries) {
        this.queries = queries;
    }

    /** Newest first. */
    @GetMapping
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    @PagingParameters
    public PageResponse<HandlerComplaintListItem> all(@Parameter(hidden = true) @SortableFields({}) PageQuery page) {
        return queries.all(CurrentUser.require(), page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public HandlerComplaintView open(@PathVariable UUID id) {
        return queries.open(CurrentUser.require(), id);
    }

    /** Who can be assigned now. */
    @GetMapping("/handlers")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public List<HandlerPerson> handlers() {
        return queries.handlers();
    }
}
