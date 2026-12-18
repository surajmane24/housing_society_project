package com.hsp.billing.controller;

import com.hsp.billing.dto.ChargeHeadCreate;
import com.hsp.billing.dto.ChargeHeadDetails;
import com.hsp.billing.dto.ChargeHeadListItem;
import com.hsp.billing.dto.ChargeHeadUpdate;
import com.hsp.billing.dto.HeadFlatsUpdate;
import com.hsp.billing.dto.HeadFlatsView;
import com.hsp.billing.dto.HeadVersion;
import com.hsp.billing.dto.NewRateRequest;
import com.hsp.billing.service.ChargeHeadService;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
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

/** Charge heads, rates and selected flats (F-004 design 3.3). */
@RestController
@RequestMapping("/api/v1/charge-heads")
public class ChargeHeadController {

    private final ChargeHeadService service;

    public ChargeHeadController(ChargeHeadService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    @PagingParameters
    public PageResponse<ChargeHeadListItem> list(@RequestParam(required = false) Boolean active,
            @Parameter(hidden = true) @SortableFields({"displayOrder", "name"}) PageQuery page) {
        return service.list(active, page);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ResponseEntity<ChargeHeadDetails> create(@Valid @RequestBody ChargeHeadCreate request) {
        ChargeHeadDetails created = service.create(CurrentUser.require(), request);
        return ResponseEntity.created(URI.create("/api/v1/charge-heads/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ChargeHeadDetails get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ChargeHeadDetails update(@PathVariable UUID id, @Valid @RequestBody ChargeHeadUpdate request) {
        return service.update(CurrentUser.require(), id, request);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ChargeHeadDetails activate(@PathVariable UUID id, @Valid @RequestBody HeadVersion request) {
        return service.setActive(CurrentUser.require(), id, request.version(), true);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ChargeHeadDetails deactivate(@PathVariable UUID id, @Valid @RequestBody HeadVersion request) {
        return service.setActive(CurrentUser.require(), id, request.version(), false);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam Long version) {
        service.delete(CurrentUser.require(), id, version);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/rates")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ResponseEntity<ChargeHeadDetails> addRate(@PathVariable UUID id, @Valid @RequestBody NewRateRequest request) {
        return ResponseEntity.status(201).body(service.addRate(CurrentUser.require(), id, request));
    }

    @DeleteMapping("/{id}/rates/{rateId}")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ChargeHeadDetails removeRate(@PathVariable UUID id, @PathVariable UUID rateId, @RequestParam Long version) {
        return service.removeRate(CurrentUser.require(), id, rateId, version);
    }

    @GetMapping("/{id}/flats")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public HeadFlatsView flats(@PathVariable UUID id) {
        return service.flats(id);
    }

    @PutMapping("/{id}/flats")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public HeadFlatsView saveFlats(@PathVariable UUID id, @Valid @RequestBody HeadFlatsUpdate request) {
        return service.saveFlats(CurrentUser.require(), id, request);
    }
}
