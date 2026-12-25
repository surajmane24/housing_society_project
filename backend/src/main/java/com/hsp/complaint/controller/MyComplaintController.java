package com.hsp.complaint.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.ComplaintForm;
import com.hsp.complaint.dto.ComplaintRatingForm;
import com.hsp.complaint.dto.MyComplaintCommentForm;
import com.hsp.complaint.dto.MyComplaintConfirmForm;
import com.hsp.complaint.dto.MyComplaintNotSolvedForm;
import com.hsp.complaint.dto.MyComplaintWithdrawForm;
import com.hsp.complaint.dto.MyComplaintsShown;
import com.hsp.complaint.dto.ResidentComplaintListItem;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.service.ComplaintEntryService;
import com.hsp.complaint.service.ComplaintEntryService.Written;
import com.hsp.complaint.service.ComplaintQueryService;
import com.hsp.complaint.service.ComplaintRaiseService;
import com.hsp.complaint.service.ComplaintRaiseService.Raised;
import com.hsp.complaint.service.ComplaintRaiserService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The complaints of the person himself (F-009 design 3.1). Every answer is a {@code Resident...} type, whoever asks ({@code ResidentViewShapeTest}). Which
 * complaints: {@code ComplaintVisibility}.
 */
@RestController
@RequestMapping("/api/v1/my-complaints")
public class MyComplaintController {

    private static final String KEY = "Idempotency-Key";

    private final ComplaintQueryService queries;
    private final ComplaintRaiseService commands;
    private final ComplaintRaiserService steps;
    private final ComplaintEntryService entries;

    public MyComplaintController(ComplaintQueryService queries, ComplaintRaiseService commands, ComplaintRaiserService steps, ComplaintEntryService entries) {
        this.queries = queries;
        this.commands = commands;
        this.steps = steps;
        this.entries = entries;
    }

    /** Newest first. */
    @GetMapping
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    @PagingParameters
    public PageResponse<ResidentComplaintListItem> mine(@RequestParam(defaultValue = "NOT_CLOSED") MyComplaintsShown show, @RequestParam(required = false) String q,
            @Parameter(hidden = true) @SortableFields({}) PageQuery page) {
        return queries.mine(CurrentUser.require(), show, q, page);
    }

    /** 201 for a new complaint; 200 with the saved one when the same form comes again (AC-2.6). */
    @PostMapping
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResponseEntity<ResidentComplaintView> raise(@RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody ComplaintForm form) {
        Raised r = commands.raise(CurrentUser.require(), idempotencyKey, form);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.complaint());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResidentComplaintView open(@PathVariable UUID id) {
        return queries.openMine(CurrentUser.require(), id);
    }

    // ---- steps; each answers with the complaint as it is afterwards, also when the same request comes again ----

    /** A comment of the raiser (AC-10.1); 200 when the same request came before. */
    @PostMapping("/{id}/comments")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResponseEntity<ResidentComplaintView> comment(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody MyComplaintCommentForm form) {
        Written<ResidentComplaintView> w = entries.comment(CurrentUser.require(), id, idempotencyKey, form);
        return ResponseEntity.status(w.created() ? HttpStatus.CREATED : HttpStatus.OK).body(w.complaint());
    }

    /** "Yes, it is solved" (AC-9.2). */
    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResidentComplaintView confirm(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody MyComplaintConfirmForm form) {
        return steps.confirm(CurrentUser.require(), id, idempotencyKey, form);
    }

    /** "No, it is not solved" (AC-9.3). */
    @PostMapping("/{id}/not-solved")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResidentComplaintView notSolved(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody MyComplaintNotSolvedForm form) {
        return steps.notSolved(CurrentUser.require(), id, idempotencyKey, form);
    }

    /** AC-9.4. */
    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResidentComplaintView withdraw(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody MyComplaintWithdrawForm form) {
        return steps.withdraw(CurrentUser.require(), id, idempotencyKey, form);
    }

    /** AC-12.1. */
    @PostMapping("/{id}/rating")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    public ResidentComplaintView rate(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody ComplaintRatingForm form) {
        return steps.rate(CurrentUser.require(), id, idempotencyKey, form);
    }
}
