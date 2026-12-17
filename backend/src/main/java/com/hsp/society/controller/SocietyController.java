package com.hsp.society.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.society.dto.SocietyProfile;
import com.hsp.society.dto.SocietyProfileUpdate;
import com.hsp.society.service.SocietyProfileService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The society of the caller (F-003 design 3.1). There is no id in the path: the society is the one of the session. */
@RestController
@RequestMapping("/api/v1/society")
public class SocietyController {

    private final SocietyProfileService profile;

    public SocietyController(SocietyProfileService profile) {
        this.profile = profile;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SOCIETY_VIEW')")
    public SocietyProfile get() {
        return profile.get(CurrentUser.require());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('SOCIETY_EDIT')")
    public SocietyProfile update(@Valid @RequestBody SocietyProfileUpdate request) {
        return profile.update(CurrentUser.require(), request);
    }
}
