package com.hsp.complaint.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.ComplaintAssigneeForm;
import com.hsp.complaint.dto.ComplaintCategoryForm;
import com.hsp.complaint.dto.ComplaintEntryForm;
import com.hsp.complaint.dto.ComplaintReopenForm;
import com.hsp.complaint.dto.ComplaintResolveForm;
import com.hsp.complaint.dto.ComplaintStepForm;
import com.hsp.complaint.dto.ComplaintWorkForm;
import com.hsp.complaint.dto.HandlerComplaintListItem;
import com.hsp.complaint.dto.HandlerComplaintView;
import com.hsp.complaint.dto.HandlerPerson;
import com.hsp.complaint.service.ComplaintEntryService;
import com.hsp.complaint.service.ComplaintEntryService.Written;
import com.hsp.complaint.service.ComplaintHandlerService;
import com.hsp.complaint.service.ComplaintQueryService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** All complaints of the society, for handlers (F-009 design 3.1). There is no export (AC-6.10). */
@RestController
@RequestMapping("/api/v1/complaints")
public class ComplaintController {

    private static final String KEY = "Idempotency-Key";

    private final ComplaintQueryService queries;
    private final ComplaintHandlerService steps;
    private final ComplaintEntryService entries;

    public ComplaintController(ComplaintQueryService queries, ComplaintHandlerService steps, ComplaintEntryService entries) {
        this.queries = queries;
        this.steps = steps;
        this.entries = entries;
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

    // ---- steps; each answers with the complaint as it is afterwards, also when the same request comes again (AC-8.9) ----

    @PutMapping("/{id}/assignee")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public HandlerComplaintView assign(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody ComplaintAssigneeForm form) {
        return steps.assign(CurrentUser.require(), id, idempotencyKey, form);
    }

    @PutMapping("/{id}/work-given-to")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public HandlerComplaintView giveWorkTo(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody ComplaintWorkForm form) {
        return steps.giveWorkTo(CurrentUser.require(), id, idempotencyKey, form);
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public HandlerComplaintView start(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody ComplaintStepForm form) {
        return steps.start(CurrentUser.require(), id, idempotencyKey, form);
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public HandlerComplaintView resolve(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody ComplaintResolveForm form) {
        return steps.resolve(CurrentUser.require(), id, idempotencyKey, form);
    }

    @PostMapping("/{id}/reopen")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public HandlerComplaintView reopen(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody ComplaintReopenForm form) {
        return steps.reopen(CurrentUser.require(), id, idempotencyKey, form);
    }

    @PutMapping("/{id}/category")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public HandlerComplaintView changeCategory(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody ComplaintCategoryForm form) {
        return steps.changeCategory(CurrentUser.require(), id, idempotencyKey, form);
    }

    /** An internal note, or a comment for the resident (AC-10.3, AC-10.4); 200 when the same request came before. */
    @PostMapping("/{id}/entries")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    public ResponseEntity<HandlerComplaintView> noteOrReply(@PathVariable UUID id, @RequestHeader(value = KEY, required = false) String idempotencyKey, @Valid @RequestBody ComplaintEntryForm form) {
        Written<HandlerComplaintView> w = entries.noteOrReply(CurrentUser.require(), id, idempotencyKey, form);
        return ResponseEntity.status(w.created() ? HttpStatus.CREATED : HttpStatus.OK).body(w.complaint());
    }
}
