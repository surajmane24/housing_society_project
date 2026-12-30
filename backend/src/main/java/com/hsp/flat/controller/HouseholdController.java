package com.hsp.flat.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.flat.dto.AddOwnerRequest;
import com.hsp.flat.dto.CoTenantRequest;
import com.hsp.flat.dto.DatedVersionRequest;
import com.hsp.flat.dto.EndPreview;
import com.hsp.flat.dto.EndPreviewRequest;
import com.hsp.flat.dto.FamilyAddRequest;
import com.hsp.flat.dto.FlatDetails;
import com.hsp.flat.dto.LinkDatesRequest;
import com.hsp.flat.dto.LinkResult;
import com.hsp.flat.dto.TenancyRequest;
import com.hsp.flat.dto.TenancyUpdate;
import com.hsp.flat.dto.TransferRequest;
import com.hsp.flat.dto.VersionOnly;
import com.hsp.flat.service.LinkCommandService;
import com.hsp.people.service.PeopleAdminLimit;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Owners, tenants, family and links of a flat, for the Society Admin (F-003 design 3.4). The flat in the path must own the link or
 * tenancy in the path, otherwise 404. Every endpoint needs {@code RESIDENTS_MANAGE}. An endpoint that can invite a new person runs inside
 * {@link PeopleAdminLimit#countingWhatWasLookedAt} (B-116).
 */
@RestController
@RequestMapping("/api/v1/flats/{flatId}")
public class HouseholdController {

    private final LinkCommandService commands;
    private final PeopleAdminLimit limit;

    public HouseholdController(LinkCommandService commands, PeopleAdminLimit limit) {
        this.commands = commands;
        this.limit = limit;
    }

    @PostMapping("/owners")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public ResponseEntity<LinkResult> addOwner(@PathVariable UUID flatId, @Valid @RequestBody AddOwnerRequest request) {
        LinkResult result = limit.countingWhatWasLookedAt(() -> commands.addOwner(CurrentUser.require(), flatId, request));
        return ResponseEntity.created(URI.create("/api/v1/flats/" + flatId)).body(result);
    }

    @PostMapping("/transfer")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public FlatDetails transfer(@PathVariable UUID flatId, @Valid @RequestBody TransferRequest request) {
        return limit.countingWhatWasLookedAt(() -> commands.transfer(CurrentUser.require(), flatId, request));
    }

    @PostMapping("/tenancy")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public ResponseEntity<FlatDetails> startTenancy(@PathVariable UUID flatId, @Valid @RequestBody TenancyRequest request) {
        FlatDetails details = limit.countingWhatWasLookedAt(() -> commands.startTenancy(CurrentUser.require(), flatId, request));
        return ResponseEntity.created(URI.create("/api/v1/flats/" + flatId)).body(details);
    }

    @PutMapping("/tenancy/{tenancyId}")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public FlatDetails updateTenancy(@PathVariable UUID flatId, @PathVariable UUID tenancyId, @Valid @RequestBody TenancyUpdate request) {
        return commands.updateTenancy(CurrentUser.require(), flatId, tenancyId, request);
    }

    @PostMapping("/tenancy/{tenancyId}/tenants")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public ResponseEntity<LinkResult> addCoTenant(@PathVariable UUID flatId, @PathVariable UUID tenancyId, @Valid @RequestBody CoTenantRequest request) {
        LinkResult result = limit.countingWhatWasLookedAt(() -> commands.addCoTenant(CurrentUser.require(), flatId, tenancyId, request));
        return ResponseEntity.created(URI.create("/api/v1/flats/" + flatId)).body(result);
    }

    @PostMapping("/tenancy/{tenancyId}/move-out")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public FlatDetails moveOut(@PathVariable UUID flatId, @PathVariable UUID tenancyId, @Valid @RequestBody DatedVersionRequest request) {
        return commands.moveOut(CurrentUser.require(), flatId, tenancyId, request);
    }

    @PostMapping("/family")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public ResponseEntity<LinkResult> addFamily(@PathVariable UUID flatId, @Valid @RequestBody FamilyAddRequest request) {
        LinkResult result = limit.countingWhatWasLookedAt(() -> commands.addFamily(CurrentUser.require(), flatId, request));
        return ResponseEntity.created(URI.create("/api/v1/flats/" + flatId)).body(result);
    }

    @PostMapping("/links/{linkId}/end")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public FlatDetails endLink(@PathVariable UUID flatId, @PathVariable UUID linkId, @Valid @RequestBody DatedVersionRequest request) {
        return commands.endLink(CurrentUser.require(), flatId, linkId, request);
    }

    @PostMapping("/links/{linkId}/primary")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public FlatDetails makePrimary(@PathVariable UUID flatId, @PathVariable UUID linkId, @Valid @RequestBody VersionOnly request) {
        return commands.makePrimary(CurrentUser.require(), flatId, linkId, request);
    }

    @PutMapping("/links/{linkId}/dates")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public FlatDetails correctDates(@PathVariable UUID flatId, @PathVariable UUID linkId, @Valid @RequestBody LinkDatesRequest request) {
        return commands.correctDates(CurrentUser.require(), flatId, linkId, request);
    }

    @DeleteMapping("/links/{linkId}")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public FlatDetails removeByMistake(@PathVariable UUID flatId, @PathVariable UUID linkId, @RequestParam Long version) {
        return commands.removeByMistake(CurrentUser.require(), flatId, linkId, version);
    }

    @PostMapping("/end-preview")
    @PreAuthorize("hasAuthority('RESIDENTS_MANAGE')")
    public EndPreview endPreview(@PathVariable UUID flatId, @Valid @RequestBody EndPreviewRequest request) {
        return commands.endPreview(CurrentUser.require(), flatId, request);
    }
}
