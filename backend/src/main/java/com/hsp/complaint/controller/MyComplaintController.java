package com.hsp.complaint.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.ResidentComplaintListItem;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.service.ComplaintQueryService;
import io.swagger.v3.oas.annotations.Parameter;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The complaints of the person himself (F-009 design 3.1). Every answer is a {@code Resident...} type, whoever asks ({@code ResidentViewShapeTest}). Which
 * complaints: {@code ComplaintVisibility}.
 */
@RestController
@RequestMapping("/api/v1/my-complaints")
public class MyComplaintController {

    private final ComplaintQueryService queries;

    public MyComplaintController(ComplaintQueryService queries) {
        this.queries = queries;
    }

    /** Newest first. */
    @GetMapping
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    @PagingParameters
    public PageResponse<ResidentComplaintListItem> mine(@Parameter(hidden = true) @SortableFields({}) PageQuery page) {
        return queries.mine(CurrentUser.require(), page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResidentComplaintView open(@PathVariable UUID id) {
        return queries.openMine(CurrentUser.require(), id);
    }
}
