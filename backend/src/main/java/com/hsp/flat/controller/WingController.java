package com.hsp.flat.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.flat.dto.WingCreate;
import com.hsp.flat.dto.WingItem;
import com.hsp.flat.dto.WingUpdate;
import com.hsp.flat.service.WingService;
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

/** The wings of my society (F-003 design 3.2). A wing of another society is 404. */
@RestController
@RequestMapping("/api/v1/wings")
public class WingController {

    private final WingService wings;

    public WingController(WingService wings) {
        this.wings = wings;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FLATS_VIEW')")
    @PagingParameters
    public PageResponse<WingItem> list(@Parameter(hidden = true) @SortableFields({"code", "name"}) PageQuery page) {
        return wings.list(page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FLATS_VIEW')")
    public WingItem get(@PathVariable UUID id) {
        return wings.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('FLATS_EDIT')")
    public ResponseEntity<WingItem> create(@Valid @RequestBody WingCreate request) {
        WingItem created = wings.create(CurrentUser.require(), request);
        return ResponseEntity.created(URI.create("/api/v1/wings/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('FLATS_EDIT')")
    public WingItem update(@PathVariable UUID id, @Valid @RequestBody WingUpdate request) {
        return wings.update(CurrentUser.require(), id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('FLATS_EDIT')")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam Long version) {
        wings.delete(CurrentUser.require(), id, version);
        return ResponseEntity.noContent().build();
    }
}
