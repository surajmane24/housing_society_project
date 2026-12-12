package com.hsp.flat.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.flat.dto.ConfirmLinksRequest;
import com.hsp.flat.dto.ConfirmLinksResult;
import com.hsp.flat.dto.Proposal;
import com.hsp.flat.service.LinkProposalService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** US-10: "Link residents to flats" for the Society Admin (F-003 design 3.6). */
@RestController
@RequestMapping("/api/v1/flat-link-proposals")
public class LinkProposalController {

    private final LinkProposalService service;

    public LinkProposalController(LinkProposalService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    @PagingParameters
    public PageResponse<Proposal> list(@Parameter(hidden = true) @SortableFields({"name"}) PageQuery page) {
        return service.list(CurrentUser.require(), page);
    }

    @PostMapping("/confirm")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public ConfirmLinksResult confirm(@Valid @RequestBody ConfirmLinksRequest request) {
        return service.confirm(CurrentUser.require(), request);
    }
}
