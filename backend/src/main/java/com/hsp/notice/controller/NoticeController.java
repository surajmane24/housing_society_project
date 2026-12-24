package com.hsp.notice.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.notice.dto.NoticeAudience;
import com.hsp.notice.dto.NoticeChange;
import com.hsp.notice.dto.NoticeDetails;
import com.hsp.notice.dto.NoticeFeedItem;
import com.hsp.notice.dto.NoticeForm;
import com.hsp.notice.dto.NoticePublishRequest;
import com.hsp.notice.dto.NoticeVersionRequest;
import com.hsp.notice.dto.NoticeWithdrawRequest;
import com.hsp.notice.entity.NoticeCategory;
import com.hsp.notice.service.NoticeCommandService;
import com.hsp.notice.service.NoticeCommandService.Created;
import com.hsp.notice.service.NoticeQueryService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Notices (F-008 design 3.1): the writes of the committee, the feed and one notice for every reader. Who sees what is not decided here. */
@RestController
@Validated
@RequestMapping("/api/v1/notices")
public class NoticeController {

    private final NoticeQueryService queries;
    private final NoticeCommandService commands;

    public NoticeController(NoticeQueryService queries, NoticeCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('NOTICES_VIEW')")
    @PagingParameters
    public PageResponse<NoticeFeedItem> feed(@RequestParam(required = false) NoticeCategory category, @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) String q, @Parameter(hidden = true) @SortableFields({}) PageQuery page) {
        return queries.feed(CurrentUser.require(), category, unreadOnly, q, page);
    }

    /** Also records that the caller has read a live notice (R-3). */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('NOTICES_VIEW')")
    public NoticeDetails open(@PathVariable UUID id) {
        return queries.open(CurrentUser.require(), id);
    }

    @GetMapping("/audience")
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    public NoticeAudience audience() {
        return queries.audience(CurrentUser.require());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    public ResponseEntity<NoticeDetails> create(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey, @Valid @RequestBody NoticeForm form) {
        Created r = commands.create(CurrentUser.require(), idempotencyKey, form);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.notice());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    public NoticeDetails change(@PathVariable UUID id, @Valid @RequestBody NoticeChange request) {
        return commands.change(CurrentUser.require(), id, request);
    }

    /** Only a draft. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @RequestParam Long version) {
        commands.delete(CurrentUser.require(), id, version);
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    public NoticeDetails publish(@PathVariable UUID id, @Valid @RequestBody NoticePublishRequest request) {
        return commands.publish(CurrentUser.require(), id, request.version(), Boolean.TRUE.equals(request.urgent()));
    }

    @PostMapping("/{id}/pin")
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    public NoticeDetails pin(@PathVariable UUID id, @Valid @RequestBody NoticeVersionRequest request) {
        return commands.pin(CurrentUser.require(), id, request.version());
    }

    @PostMapping("/{id}/unpin")
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    public NoticeDetails unpin(@PathVariable UUID id, @Valid @RequestBody NoticeVersionRequest request) {
        return commands.unpin(CurrentUser.require(), id, request.version());
    }

    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    public NoticeDetails withdraw(@PathVariable UUID id, @Valid @RequestBody NoticeWithdrawRequest request) {
        return commands.withdraw(CurrentUser.require(), id, request.version(), request.reason());
    }
}
