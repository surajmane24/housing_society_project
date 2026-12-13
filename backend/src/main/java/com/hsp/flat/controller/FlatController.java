package com.hsp.flat.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.flat.dto.FlatDetails;
import com.hsp.flat.dto.FlatListItem;
import com.hsp.flat.dto.FlatRequest;
import com.hsp.flat.dto.LinkView;
import com.hsp.flat.service.FlatCommandService;
import com.hsp.flat.service.FlatQueryService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The flats of my society (F-003 design 3.3). A flat of another society is 404. */
@RestController
@RequestMapping("/api/v1/flats")
public class FlatController {

    private final FlatQueryService query;
    private final FlatCommandService commands;
    private final com.hsp.flat.service.FlatExportService exports;
    private final java.time.Clock clock;

    public FlatController(FlatQueryService query, FlatCommandService commands, com.hsp.flat.service.FlatExportService exports, java.time.Clock clock) {
        this.query = query;
        this.commands = commands;
        this.exports = exports;
        this.clock = clock;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FLATS_VIEW')")
    @PagingParameters
    public PageResponse<FlatListItem> list(@RequestParam(required = false) String search, @RequestParam(required = false) UUID wingId,
            @RequestParam(required = false) String type, @RequestParam(required = false) String use, @RequestParam(required = false) String occupancy,
            @Parameter(hidden = true) @SortableFields({"label", "floor", "area", "type"}) PageQuery page) {
        return query.list(CurrentUser.require(), search, wingId, type, use, occupancy, page);
    }

    /** AC-12.1: the flats of the list (same filters, no paging) as Excel. Society Admin and Treasurer (AC-12.5). */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('FLATS_EXPORT')")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", content = @io.swagger.v3.oas.annotations.media.Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            schema = @io.swagger.v3.oas.annotations.media.Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String search, @RequestParam(required = false) UUID wingId,
            @RequestParam(required = false) String type, @RequestParam(required = false) String use, @RequestParam(required = false) String occupancy) {
        byte[] file = exports.export(CurrentUser.require(), search, wingId, type, use, occupancy);
        return FlatImportController.file(file, "flats-" + com.hsp.common.time.BusinessTime.today(clock) + ".xlsx");
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('FLATS_VIEW')")
    @PagingParameters
    public PageResponse<LinkView> history(@PathVariable UUID id, @Parameter(hidden = true) @SortableFields({"movedOutOn"}) PageQuery page) {
        return query.history(CurrentUser.require(), id, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FLATS_VIEW')")
    public FlatDetails get(@PathVariable UUID id) {
        return query.get(CurrentUser.require(), id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('FLATS_EDIT')")
    public ResponseEntity<FlatDetails> create(@Valid @RequestBody FlatRequest request) {
        FlatDetails created = commands.create(CurrentUser.require(), request);
        return ResponseEntity.created(URI.create("/api/v1/flats/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('FLATS_EDIT')")
    public FlatDetails update(@PathVariable UUID id, @Valid @RequestBody FlatRequest request) {
        return commands.update(CurrentUser.require(), id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('FLATS_EDIT')")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam Long version) {
        commands.delete(CurrentUser.require(), id, version);
        return ResponseEntity.noContent().build();
    }
}
