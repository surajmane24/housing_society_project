package com.hsp.complaint.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.ComplaintForm;
import com.hsp.complaint.dto.ResidentComplaintListItem;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.service.ComplaintQueryService;
import com.hsp.complaint.service.ComplaintRaiseService;
import com.hsp.complaint.service.ComplaintRaiseService.Raised;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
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
    private final ComplaintRaiseService commands;

    public MyComplaintController(ComplaintQueryService queries, ComplaintRaiseService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    /** Newest first. */
    @GetMapping
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    @PagingParameters
    public PageResponse<ResidentComplaintListItem> mine(@Parameter(hidden = true) @SortableFields({}) PageQuery page) {
        return queries.mine(CurrentUser.require(), page);
    }

    /** 201 for a new complaint; 200 with the saved one when the same form comes again (AC-2.6). */
    @PostMapping
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResponseEntity<ResidentComplaintView> raise(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey, @Valid @RequestBody ComplaintForm form) {
        Raised r = commands.raise(CurrentUser.require(), idempotencyKey, form);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.complaint());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResidentComplaintView open(@PathVariable UUID id) {
        return queries.openMine(CurrentUser.require(), id);
    }
}
