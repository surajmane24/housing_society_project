package com.hsp.flat.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.flat.dto.DatedVersionRequest;
import com.hsp.flat.dto.MyFamilyRequest;
import com.hsp.flat.dto.MyFamilyResult;
import com.hsp.flat.dto.MyFlat;
import com.hsp.flat.service.LinkCommandService;
import com.hsp.flat.service.MyFlatService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * My flats (F-003 design 3.5): only flats where the caller has a current link; the household of the caller only. The member id
 * always comes from the session, never from the request.
 */
@RestController
@RequestMapping("/api/v1/my-flats")
public class MyFlatController {

    private final MyFlatService service;
    private final LinkCommandService commands;

    public MyFlatController(MyFlatService service, LinkCommandService commands) {
        this.service = service;
        this.commands = commands;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('MY_FLAT')")
    public List<MyFlat> list() {
        return service.list(CurrentUser.require());
    }

    @GetMapping("/{flatId}")
    @PreAuthorize("hasAuthority('MY_FLAT')")
    public MyFlat get(@PathVariable UUID flatId) {
        return service.get(CurrentUser.require(), flatId);
    }

    @PostMapping("/{flatId}/family")
    @PreAuthorize("hasAuthority('HOUSEHOLD_FAMILY')")
    public ResponseEntity<MyFamilyResult> addFamily(@PathVariable UUID flatId, @Valid @RequestBody MyFamilyRequest request) {
        MyFamilyResult result = commands.addFamilyAsResident(CurrentUser.require(), flatId, request).orThrow();
        return ResponseEntity.created(URI.create("/api/v1/my-flats/" + flatId)).body(result);
    }

    @PostMapping("/{flatId}/family/{linkId}/end")
    @PreAuthorize("hasAuthority('HOUSEHOLD_FAMILY')")
    public MyFlat endFamily(@PathVariable UUID flatId, @PathVariable UUID linkId, @Valid @RequestBody DatedVersionRequest request) {
        return commands.endFamilyAsResident(CurrentUser.require(), flatId, linkId, request);
    }
}
