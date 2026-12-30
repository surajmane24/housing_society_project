package com.hsp.common.web;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * What the screen "System status" asks (B-104, design 13.2), for everybody who is logged in. The login check reads the session from the database before this
 * is reached, so an answer says that the proxy, the API and the database work; there is nothing more to look at here. The addresses for the operator
 * ({@code /actuator}) stay closed at the proxy (ADR-019).
 */
@RestController
@RequestMapping("/api/v1/status")
public class StatusController {

    /** One word and nothing else: no version, no part, no detail. */
    public record ServerStatus(@Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = "UP") String status) {}

    @GetMapping
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public ResponseEntity<ServerStatus> status() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ServerStatus("UP"));
    }
}
